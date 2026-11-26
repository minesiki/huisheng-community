package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.UserContext;
import com.tieba.common.constant.Constants;
import com.tieba.dto.request.BoardSaveReq;
import com.tieba.entity.Board;
import com.tieba.entity.BoardMember;
import com.tieba.mapper.BoardMapper;
import com.tieba.mapper.BoardMemberMapper;
import com.tieba.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 后台吧管理（UC58–UC63）。
 *
 * <p><b>UC62 任命吧主是全项目第二个并发敏感点</b>（见 docs/01 第 6.5.1 节）：
 * MySQL 无法用"部分唯一索引"约束"每个吧只能有一行 role='owner'"，
 * 必须"先加锁（FOR UPDATE 锁吧行）、再做存在性检查"，否则两个管理员同时任命会写出两个吧主。
 *
 * <p>另外，<b>目标用户可能早已关注该吧</b>（表中已有 role='member' 的行），
 * 因此必须用 upsert 语义而不是裸 INSERT，否则会撞 uk_board_user。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminBoardService {

    private final BoardMapper boardMapper;
    private final BoardMemberMapper boardMemberMapper;
    private final UserMapper userMapper;

    // ---------------- UC58 查看吧列表 ----------------

    public PageResult<Board> page(Integer page, Integer size) {
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        long total = boardMapper.countAdminPage();
        List<Board> records = total == 0
                ? List.of() : boardMapper.selectAdminPage(PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    // ---------------- UC59 新增吧 ----------------

    @Transactional(rollbackFor = Exception.class)
    public String create(BoardSaveReq req) {
        if (req.getName() == null || req.getName().isBlank()) {
            throw ErrorCode.PARAM_INVALID.toException("请输入吧名");
        }
        if (boardMapper.countByName(req.getName().trim()) > 0) {
            throw ErrorCode.BOARD_NAME_EXISTS.toException();
        }
        Board board = new Board();
        board.setName(req.getName().trim());
        board.setDescription(req.getDescription());
        board.setAvatar(req.getAvatar());
        boardMapper.insert(board);
        log.info("管理员 {} 新增吧 {}", UserContext.getUserId(), board.getName());
        return String.valueOf(board.getId());
    }

    // ---------------- UC60 编辑吧 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void update(Long boardId, BoardSaveReq req) {
        Board existing = requireBoard(boardId);
        if (req.getName() != null && !req.getName().isBlank()
                && boardMapper.countByNameExclude(req.getName().trim(), boardId) > 0) {
            throw ErrorCode.BOARD_NAME_EXISTS.toException();
        }
        Board board = new Board();
        board.setId(boardId);
        board.setName(req.getName() == null || req.getName().isBlank()
                ? existing.getName() : req.getName().trim());
        board.setDescription(req.getDescription());
        board.setStatus(req.getStatus() == null ? existing.getStatus() : req.getStatus());
        boardMapper.updateByAdmin(board);
    }

    // ---------------- UC61 删除吧 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long boardId) {
        requireBoard(boardId);
        boardMapper.logicalDelete(boardId);
        log.info("管理员 {} 删除了吧 {}", UserContext.getUserId(), boardId);
    }

    // ---------------- UC62 任命吧主 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void assignOwner(Long boardId, Long userId) {
        // ① 先锁吧行，使并发的第二次任命串行等待
        Board board = boardMapper.selectByIdForUpdate(boardId);
        if (board == null) {
            throw ErrorCode.NOT_FOUND.toException("吧不存在");
        }
        if (userMapper.selectById(userId) == null) {
            throw ErrorCode.NOT_FOUND.toException("用户不存在");
        }

        // ② 再检查是否已有吧主（必须在加锁之后，否则存在竞态窗口）
        BoardMember currentOwner = boardMemberMapper.selectOwner(boardId);
        if (currentOwner != null && !currentOwner.getUserId().equals(userId)) {
            throw ErrorCode.BOARD_HAS_OWNER.toException("该吧已有吧主，请先撤销");
        }

        // ③ 该用户可能早已关注该吧，必须 upsert 而不是裸 INSERT（否则撞 uk_board_user）
        BoardMember existing = boardMemberMapper.selectByBoardAndUser(boardId, userId);
        boardMemberMapper.upsertOwner(boardId, userId);
        if (existing == null) {
            boardMapper.incrMemberCount(boardId, 1);
        }
        log.info("管理员 {} 任命用户 {} 为吧 {} 的吧主", UserContext.getUserId(), userId, boardId);
    }

    // ---------------- UC63 撤销吧主 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void removeOwner(Long boardId) {
        requireBoard(boardId);
        BoardMember owner = boardMemberMapper.selectOwner(boardId);
        if (owner == null) {
            throw ErrorCode.PARAM_INVALID.toException("该吧当前没有吧主");
        }
        // 降为普通成员，不删行（该用户仍是关注者）
        boardMemberMapper.demoteOwner(boardId, owner.getUserId());
        log.info("管理员 {} 撤销了吧 {} 的吧主", UserContext.getUserId(), boardId);
    }

    private Board requireBoard(Long boardId) {
        Board board = boardMapper.selectById(boardId);
        if (board == null) {
            throw ErrorCode.NOT_FOUND.toException("吧不存在");
        }
        return board;
    }
}
