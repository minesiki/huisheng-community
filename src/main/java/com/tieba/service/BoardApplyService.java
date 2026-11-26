package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.UserContext;
import com.tieba.common.constant.Constants;
import com.tieba.dto.request.CreateBoardApplyReq;
import com.tieba.dto.vo.BoardApplyVO;
import com.tieba.entity.Board;
import com.tieba.entity.BoardApply;
import com.tieba.mapper.BoardApplyMapper;
import com.tieba.mapper.BoardMapper;
import com.tieba.mapper.BoardMemberMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 建吧申请全流程（UC20、UC21、UC64、UC65、UC66）。
 *
 * <p><b>UC65 审核通过是本系统最复杂的事务</b>：跨 4 张表 + 1 次行锁 + 事务提交后推送通知。
 * 详见 docs/01 第 6.1 节。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BoardApplyService {

    private final BoardApplyMapper boardApplyMapper;
    private final BoardMapper boardMapper;
    private final BoardMemberMapper boardMemberMapper;
    private final NotificationService notificationService;

    // ---------------- UC20 申请创建吧 ----------------

    /**
     * 提交建吧申请。
     *
     * <p><b>本用例只创建申请，不创建吧</b>——吧的创建发生在 UC65。
     * 这是本系统区分"申请"与"审批"两个职责的关键。
     */
    @Transactional(rollbackFor = Exception.class)
    public String apply(CreateBoardApplyReq req) {
        Long userId = UserContext.getUserId();
        String boardName = req.getBoardName().trim();

        // 备选流 3a：吧名已被占用
        if (boardMapper.countByName(boardName) > 0) {
            throw ErrorCode.BOARD_NAME_EXISTS.toException("该吧已存在，请换个名字");
        }
        // 备选流 4a：同一用户已有同吧名待审核申请
        if (boardApplyMapper.countPendingByUserAndName(userId, boardName) > 0) {
            throw ErrorCode.BOARD_APPLY_DUPLICATE.toException();
        }

        BoardApply apply = new BoardApply();
        apply.setApplicantId(userId);
        apply.setBoardName(boardName);
        apply.setBoardDesc(req.getBoardDesc());
        apply.setReason(req.getReason());
        boardApplyMapper.insert(apply);

        log.info("用户 {} 提交建吧申请：{}（申请单 {}）", userId, boardName, apply.getId());
        return String.valueOf(apply.getId());
    }

    // ---------------- UC21 查看我的建吧申请 ----------------

    public PageResult<BoardApplyVO> mine(Integer page, Integer size) {
        Long userId = UserContext.getUserId();
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        long total = boardApplyMapper.countMine(userId);
        List<BoardApplyVO> records = total == 0
                ? List.of() : boardApplyMapper.selectMine(userId, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    // ---------------- UC64 管理员查看申请列表 ----------------

    public PageResult<BoardApplyVO> adminPage(Integer status, Integer page, Integer size) {
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        long total = boardApplyMapper.countAdminPage(status);
        List<BoardApplyVO> records = total == 0
                ? List.of() : boardApplyMapper.selectAdminPage(status, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    // ---------------- UC65 审核通过（本系统最复杂的事务） ----------------

    /**
     * 审核通过建吧申请。
     *
     * <p>一个事务内完成 5 件事（docs/01 第 6.1 节）：
     * <ol>
     *   <li>{@code SELECT ... FOR UPDATE} 锁定申请单，校验状态为待审核</li>
     *   <li>校验吧名未被占用</li>
     *   <li>写入 {@code tb_board}</li>
     *   <li>写入 {@code tb_board_member}，{@code role='owner'}（申请人直接成为吧主）</li>
     *   <li>更新申请单状态 + 写通知（事务提交后经 WebSocket 推送）</li>
     * </ol>
     *
     * <p><b>第 1 步的行锁不能省：</b>两个管理员同时点"通过"时，没有行锁会建出两个同名的吧
     * （虽然 {@code uk_name} 会拦住第二个，但报错信息很难懂）。加锁后第二个请求会明确收到
     * "该申请已被处理"。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> approve(Long applyId) {
        Long adminId = UserContext.getUserId();

        // ① 加行锁 + 校验状态
        BoardApply apply = boardApplyMapper.selectByIdForUpdate(applyId);
        if (apply == null) {
            throw ErrorCode.NOT_FOUND.toException("申请单不存在");
        }
        if (!Integer.valueOf(Constants.BoardApplyStatus.PENDING).equals(apply.getStatus())) {
            throw ErrorCode.APPLY_ALREADY_HANDLED.toException();
        }

        // ② 校验吧名未被占用（注意：本表不对 board_name 建唯一索引，
        //    允许多人申请同吧名，最终由 tb_board.uk_name 兜底）
        if (boardMapper.countByName(apply.getBoardName()) > 0) {
            throw ErrorCode.BOARD_NAME_EXISTS.toException("该吧名已被占用，请驳回并要求改名");
        }

        // ③ 建吧
        Board board = new Board();
        board.setName(apply.getBoardName());
        board.setDescription(apply.getBoardDesc());
        boardMapper.insert(board);

        // ④ 申请人成为吧主。
        //    注意：新建的吧不可能已有成员记录，所以这里必然是 INSERT 分支；
        //    仍用 upsert 是为了防御历史脏数据（见 docs/01 第 4.3 节）。
        boardMemberMapper.upsertOwner(board.getId(), apply.getApplicantId());
        boardMapper.incrMemberCount(board.getId(), 1);

        // ⑤ 更新申请单（WHERE status = 0 再兜一层，并发行锁失效时也能挡住）
        int affected = boardApplyMapper.markApproved(applyId, board.getId(), adminId);
        if (affected == 0) {
            throw ErrorCode.APPLY_ALREADY_HANDLED.toException();
        }

        // ⑥ 通知申请人（先落库，事务提交后才推送）
        notificationService.saveAndPush(
                apply.getApplicantId(), null, Constants.NotificationType.BOARD_APPLY_RESULT,
                "建吧申请已通过",
                "你申请的「" + board.getName() + "」已创建成功，你已成为该吧吧主",
                Constants.TargetType.BOARD, board.getId());

        log.info("管理员 {} 通过了申请单 {}，创建吧 {}（id={}），申请人 {} 成为吧主",
                adminId, applyId, board.getName(), board.getId(), apply.getApplicantId());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("applyId", String.valueOf(applyId));
        result.put("boardId", String.valueOf(board.getId()));
        result.put("boardName", board.getName());
        result.put("ownerId", String.valueOf(apply.getApplicantId()));
        return result;
    }

    // ---------------- UC66 审核驳回 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void reject(Long applyId, String rejectReason) {
        Long adminId = UserContext.getUserId();

        BoardApply apply = boardApplyMapper.selectByIdForUpdate(applyId);
        if (apply == null) {
            throw ErrorCode.NOT_FOUND.toException("申请单不存在");
        }
        if (!Integer.valueOf(Constants.BoardApplyStatus.PENDING).equals(apply.getStatus())) {
            throw ErrorCode.APPLY_ALREADY_HANDLED.toException();
        }

        int affected = boardApplyMapper.markRejected(applyId, rejectReason, adminId);
        if (affected == 0) {
            throw ErrorCode.APPLY_ALREADY_HANDLED.toException();
        }

        notificationService.saveAndPush(
                apply.getApplicantId(), null, Constants.NotificationType.BOARD_APPLY_RESULT,
                "建吧申请被驳回",
                "你申请的「" + apply.getBoardName() + "」未通过审核，原因：" + rejectReason,
                Constants.TargetType.BOARD_APPLY, applyId);

        log.info("管理员 {} 驳回了申请单 {}，原因：{}", adminId, applyId, rejectReason);
    }
}
