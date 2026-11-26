package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.UserContext;
import com.tieba.common.constant.Constants;
import com.tieba.dto.request.CreateReportReq;
import com.tieba.dto.vo.ReportVO;
import com.tieba.entity.Post;
import com.tieba.entity.Report;
import com.tieba.entity.Reply;
import com.tieba.mapper.PostMapper;
import com.tieba.mapper.ReportMapper;
import com.tieba.mapper.ReplyMapper;
import com.tieba.util.BoardOwnerChecker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 举报：提交与处理（UC40、UC48、UC74、UC75、UC76）。
 *
 * <p><b>吧主与管理员的职责是分开的：</b>
 * <ul>
 *   <li>UC48 处理吧内举报 —— 参与者<b>只有吧主</b>，数据范围强制限定为本吧</li>
 *   <li>UC75 / UC76 处理全站举报 —— 参与者是管理员，走 /admin 前缀</li>
 * </ul>
 * 两者可复用同一个 Service 方法，但入口与数据范围校验分开（docs/02 UC48 注意事项）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportMapper reportMapper;
    private final PostMapper postMapper;
    private final ReplyMapper replyMapper;
    private final NotificationService notificationService;
    private final BoardOwnerChecker boardOwnerChecker;

    // ---------------- UC40 举报帖子/回复 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void create(CreateReportReq req) {
        Long reporterId = UserContext.getUserId();
        Long targetId = parseId(req.getTargetId());

        // 反查被举报内容所属的吧，冗余存入 board_id：
        // 否则吧主查询"本吧待处理举报"必须联表判断，既慢又难写（docs/02 UC40 注意事项）
        Long boardId;
        if (Integer.valueOf(Constants.ReportTargetType.POST).equals(req.getTargetType())) {
            Post post = postMapper.selectById(targetId);
            if (post == null) {
                throw ErrorCode.NOT_FOUND.toException("内容不存在");
            }
            boardId = post.getBoardId();
        } else {
            Reply reply = replyMapper.selectById(targetId);
            if (reply == null) {
                throw ErrorCode.NOT_FOUND.toException("内容不存在");
            }
            Post post = postMapper.selectById(reply.getPostId());
            if (post == null) {
                throw ErrorCode.NOT_FOUND.toException("内容不存在");
            }
            boardId = post.getBoardId();
        }

        // 备选流 4a：不能重复举报同一内容
        if (reportMapper.countByReporterAndTarget(reporterId, req.getTargetType(), targetId) > 0) {
            throw ErrorCode.PARAM_INVALID.toException("你已举报过该内容");
        }

        Report report = new Report();
        report.setReporterId(reporterId);
        report.setTargetType(req.getTargetType());
        report.setTargetId(targetId);
        report.setBoardId(boardId);
        report.setReason(req.getReason());
        reportMapper.insert(report);

        log.info("用户 {} 举报了 {} {}（举报单 {}）", reporterId,
                req.getTargetType() == 1 ? "帖子" : "回复", targetId, report.getId());
    }

    // ---------------- UC48 吧主：查看与处理本吧举报 ----------------

    public PageResult<ReportVO> boardPage(Long boardId, Integer status, Integer page, Integer size) {
        boardOwnerChecker.check(boardId);   // 必须是本吧吧主
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        long total = reportMapper.countBoardPage(boardId, status);
        List<ReportVO> records = total == 0
                ? List.of() : reportMapper.selectBoardPage(boardId, status, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    /** UC48 处理本吧举报：数据范围严格限定为本人担任 owner 的吧 */
    @Transactional(rollbackFor = Exception.class)
    public void handleByOwner(Long boardId, Long reportId, boolean accept, String remark) {
        boardOwnerChecker.check(boardId);
        handle(reportId, accept, remark, boardId);
    }

    // ---------------- UC74 / UC75 / UC76 管理员：全站举报 ----------------

    public PageResult<ReportVO> adminPage(Integer status, Integer page, Integer size) {
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        long total = reportMapper.countAdminPage(status);
        List<ReportVO> records = total == 0
                ? List.of() : reportMapper.selectAdminPage(status, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    /** UC75（accept=true）/ UC76（accept=false）：管理员可处理任意吧的举报 */
    @Transactional(rollbackFor = Exception.class)
    public void handleByAdmin(Long reportId, boolean accept, String remark) {
        handle(reportId, accept, remark, null);
    }

    /**
     * 举报处理的公共逻辑。
     *
     * @param restrictBoardId 非空时校验举报必须属于该吧（吧主入口）；null 表示不限制（管理员入口）
     */
    private void handle(Long reportId, boolean accept, String remark, Long restrictBoardId) {
        Long handlerId = UserContext.getUserId();
        Report report = reportMapper.selectById(reportId);
        if (report == null) {
            throw ErrorCode.NOT_FOUND.toException("举报不存在");
        }
        if (restrictBoardId != null && !restrictBoardId.equals(report.getBoardId())) {
            throw ErrorCode.NO_PERMISSION.toException("无权处理他吧的举报");
        }

        int status = accept
                ? Constants.ReportStatus.ACCEPTED
                : Constants.ReportStatus.REJECTED;

        // WHERE status = 0：已被他人处理时影响行数为 0，据此报"已被处理"，避免重复处理
        int affected = reportMapper.markHandled(reportId, status, handlerId, remark);
        if (affected == 0) {
            throw ErrorCode.REPORT_ALREADY_HANDLED.toException();
        }

        // 举报成立 → 同时逻辑删除被举报内容
        if (accept) {
            deleteTarget(report);
        }

        // 通知举报人处理结果
        notificationService.saveAndPush(report.getReporterId(), null,
                Constants.NotificationType.REPORT_RESULT,
                accept ? "举报已处理" : "举报被驳回",
                accept ? "你举报的内容已被处理，感谢反馈" : "你举报的内容经核实未违规" + 
                        (remark == null || remark.isBlank() ? "" : "，说明：" + remark),
                report.getTargetType() == 1
                        ? Constants.TargetType.POST : Constants.TargetType.REPLY,
                report.getTargetId());

        log.info("举报 {} 被处理为 {}，处理人 {}", reportId, status, handlerId);
    }

    /** 逻辑删除被举报内容；内容已不存在则跳过（备选流 4a：仍更新举报状态） */
    private void deleteTarget(Report report) {
        if (Integer.valueOf(Constants.ReportTargetType.POST).equals(report.getTargetType())) {
            Post post = postMapper.selectById(report.getTargetId());
            if (post != null) {
                postMapper.logicalDelete(post.getId());
            }
        } else {
            Reply reply = replyMapper.selectById(report.getTargetId());
            if (reply != null) {
                replyMapper.logicalDelete(reply.getId());
                if (reply.getParentId() != null && reply.getParentId() == 0L) {
                    postMapper.decrReplyCount(reply.getPostId());
                }
            }
        }
    }

    private Long parseId(String raw) {
        try {
            return Long.valueOf(raw.trim());
        } catch (Exception e) {
            throw ErrorCode.PARAM_INVALID.toException("ID 不合法");
        }
    }
}
