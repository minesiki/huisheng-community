package com.tieba.controller;

import com.tieba.annotation.Log;
import com.tieba.annotation.RequireLogin;
import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.Result;
import com.tieba.dto.request.BoardSaveReq;
import com.tieba.dto.request.HandleReportReq;
import com.tieba.dto.request.NoticeReq;
import com.tieba.dto.vo.BoardStatisticsVO;
import com.tieba.dto.vo.BoardVO;
import com.tieba.dto.vo.ReportVO;
import com.tieba.service.BoardService;
import com.tieba.service.PostService;
import com.tieba.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** 吧：浏览、关注、吧主维护、吧内举报（UC01、UC02、UC18、UC19、UC45–UC49）。 */
@Tag(name = "04 吧与吧主", description = "吧列表/详情/关注、吧主维护、吧内举报处理")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class BoardController {

    private final BoardService boardService;
    private final ReportService reportService;
    private final PostService postService;

    // ---------------- 公开 ----------------

    @Operation(summary = "浏览吧列表（UC01）/ 搜索兴趣吧",
            description = "sort=hot（默认，按成员数）/ name（按吧名）；"
                    + "keyword 可选，按吧名或简介模糊匹配，用于搜索兴趣吧。"
                    + "注意：搜吧不会写入搜索日志，也不进热搜榜")
    @GetMapping("/boards")
    public Result<PageResult<BoardVO>> list(@RequestParam(required = false) String sort,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) Integer page,
                                            @RequestParam(required = false) Integer size) {
        return Result.ok(boardService.page(sort, keyword, page, size));
    }

    @Operation(summary = "查看吧详情（UC02）",
            description = "返回 followed 与 currentUserRole，前端据此决定显示哪些按钮；未登录时分别为 0 与 null")
    @GetMapping("/boards/{id}")
    public Result<BoardVO> detail(@PathVariable Long id) {
        return Result.ok(boardService.detail(id));
    }

    // ---------------- 关注 ----------------

    @Operation(summary = "关注吧（UC18）", description = "幂等：重复关注返回成功")
    @RequireLogin
    @PostMapping("/boards/{id}/follow")
    public Result<Void> follow(@PathVariable Long id) {
        boardService.follow(id);
        return Result.ok();
    }

    @Operation(summary = "取消关注（UC19）", description = "吧主不能取消关注自己管理的吧")
    @RequireLogin
    @DeleteMapping("/boards/{id}/follow")
    public Result<Void> unfollow(@PathVariable Long id) {
        boardService.unfollow(id);
        return Result.ok();
    }

    // ---------------- 吧主维护 ----------------

    @Operation(summary = "修改吧资料（UC46）", description = "仅本吧吧主")
    @RequireLogin
    @PutMapping("/boards/{id}")
    public Result<Void> updateBoard(@PathVariable Long id, @Valid @RequestBody BoardSaveReq req) {
        boardService.updateBoard(id, req);
        return Result.ok();
    }

    @Operation(summary = "发布吧公告（UC47）", description = "仅本吧吧主")
    @RequireLogin
    @PutMapping("/boards/{id}/notice")
    public Result<Void> updateNotice(@PathVariable Long id, @Valid @RequestBody NoticeReq req) {
        boardService.updateNotice(id, req.getNotice());
        return Result.ok();
    }

    @Operation(summary = "查看吧内统计（UC49）", description = "仅本吧吧主；返回近 7 日发帖趋势")
    @RequireLogin
    @GetMapping("/boards/{id}/statistics")
    public Result<BoardStatisticsVO> statistics(@PathVariable Long id) {
        return Result.ok(boardService.statistics(id));
    }

    // ---------------- UC48 吧内举报（数据范围限定本吧） ----------------

    @Operation(summary = "本吧举报列表（UC48）", description = "仅本吧吧主，只能看到本吧的举报")
    @RequireLogin
    @GetMapping("/boards/{boardId}/reports")
    public Result<PageResult<ReportVO>> boardReports(@PathVariable Long boardId,
                                                     @RequestParam(required = false) Integer status,
                                                     @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer size) {
        return Result.ok(reportService.boardPage(boardId, status, page, size));
    }

    @Operation(summary = "处理本吧举报（UC48）",
            description = "accept=true 时同时逻辑删除被举报内容；已被他人处理返回 409/10313")
    @RequireLogin
    @Log(module = "吧务管理", operation = "处理吧内举报")
    @PutMapping("/boards/{boardId}/reports/{reportId}/handle")
    public Result<Void> handleReport(@PathVariable Long boardId,
                                     @PathVariable Long reportId,
                                     @RequestBody(required = false) HandleReportReq req) {
        boolean accept = req != null && Boolean.TRUE.equals(req.getAccept());
        String remark = req == null ? null : req.getRemark();
        reportService.handleByOwner(boardId, reportId, accept, remark);
        return Result.ok();
    }

    // ---------------- UC45 吧主删除本吧帖子 ----------------

    @Operation(summary = "吧主删除本吧帖子（UC45）",
            description = "必须校验是该帖所属吧的吧主；跨吧操作返回 403/10103")
    @RequireLogin
    @Log(module = "吧务管理", operation = "删除吧内帖子")
    @DeleteMapping("/boards/{boardId}/posts/{postId}")
    public Result<Void> ownerDeletePost(@PathVariable Long boardId, @PathVariable Long postId) {
        postService.ownerDelete(boardId, postId);
        return Result.ok();
    }
}
