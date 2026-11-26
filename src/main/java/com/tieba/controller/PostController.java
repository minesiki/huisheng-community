package com.tieba.controller;

import com.tieba.annotation.RequireLogin;
import com.tieba.common.BizException;
import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.Result;
import com.tieba.dto.request.CreatePostReq;
import com.tieba.dto.request.ToggleReq;
import com.tieba.dto.vo.HotSearchVO;
import com.tieba.dto.vo.PostDetailVO;
import com.tieba.dto.vo.PostListVO;
import com.tieba.service.HotSearchService;
import com.tieba.service.PostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 帖子：列表、搜索、详情、发帖、编辑、删除、加精、置顶（UC03–UC06、UC22–UC24、UC41–UC44）以及热搜榜（UC83）。 */
@Tag(name = "06 帖子", description = "帖子列表/搜索/热搜/详情/发布/编辑/删除/加精/置顶")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PostController {

    private final PostService postService;
    private final HotSearchService hotSearchService;

    @Operation(summary = "帖子列表（UC03/UC04）",
            description = "sort=latest（默认，按时间）/ hot（按回复数）/ essence（仅精华）；置顶帖永远排最前")
    @GetMapping("/boards/{boardId}/posts")
    public Result<PageResult<PostListVO>> list(@PathVariable Long boardId,
                                               @RequestParam(required = false) String sort,
                                               @RequestParam(required = false) Integer page,
                                               @RequestParam(required = false) Integer size) {
        return Result.ok(postService.page(boardId, sort, page, size));
    }

    @Operation(summary = "搜索帖子（UC05）", description = "标题或正文模糊匹配；关键字为空返回 400")
    @GetMapping("/search/posts")
    public Result<PageResult<PostListVO>> search(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) Integer page,
                                                 @RequestParam(required = false) Integer size) {
        return Result.ok(postService.search(keyword, page, size));
    }

    @Operation(summary = "查看热搜榜（UC83）",
            description = "公开接口，默认返回前 10 条（上限 50）。统计的是**近 24 小时的真实搜索次数**"
                    + "（每次搜索第 1 页计一次，同人同词 5 分钟内去重），不记敏感词；"
                    + "rank 由服务端计算，前端直接显示。点击某个词应调用 GET /search/posts?keyword=该词")
    @GetMapping("/search/hot")
    public Result<List<HotSearchVO>> hotSearch(@RequestParam(required = false) Integer limit) {
        return Result.ok(hotSearchService.top(limit));
    }

    @Operation(summary = "帖子详情（UC06）",
            description = "浏览量走 Redis 累加；liked/disliked/collected 在未登录时恒为 0")
    @GetMapping("/posts/{id}")
    public Result<PostDetailVO> detail(@PathVariable Long id) {
        return Result.ok(postService.detail(id));
    }

    @Operation(summary = "发帖（UC22）",
            description = "命中敏感词返回 409/10309；发帖过于频繁返回 409/10310")
    @RequireLogin
    @PostMapping("/posts")
    public Result<String> create(@Valid @RequestBody CreatePostReq req) {
        return Result.ok(postService.create(req));
    }

    @Operation(summary = "编辑自己的帖子（UC23）",
            description = "仅作者本人；已加精或已置顶的帖子不可编辑")
    @RequireLogin
    @PutMapping("/posts/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody CreatePostReq req) {
        postService.update(id, req);
        return Result.ok();
    }

    @Operation(summary = "删除自己的帖子（UC24）", description = "逻辑删除，仅作者本人")
    @RequireLogin
    @DeleteMapping("/posts/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        postService.deleteOwn(id);
        return Result.ok();
    }

    @Operation(summary = "加精/取消加精（UC41/UC42）",
            description = "请求体 {essence:true} 加精、false 取消（也兼容 {value:true}）；需为该帖所属吧的吧主")
    @RequireLogin
    @PutMapping("/posts/{postId}/essence")
    public Result<Void> essence(@PathVariable Long postId, @RequestBody ToggleReq req) {
        postService.setEssence(postId, requireToggle(req, "essence"));
        return Result.ok();
    }

    @Operation(summary = "置顶/取消置顶（UC43/UC44）",
            description = "请求体 {top:true} 置顶、false 取消（也兼容 {value:true}）；每吧最多 3 条置顶，超出返回 409/10312")
    @RequireLogin
    @PutMapping("/posts/{postId}/top")
    public Result<Void> top(@PathVariable Long postId, @RequestBody ToggleReq req) {
        postService.setTop(postId, requireToggle(req, "top"));
        return Result.ok();
    }

    /**
     * 取出开关值。
     *
     * <p>三个字段都没传时报参数错误，而不是悄悄当成 {@code false} —— 否则前端少传一个字段
     * 就会"取消加精"成功，问题会被掩盖。
     */
    private boolean requireToggle(ToggleReq req, String kind) {
        Boolean v = req.resolve(kind);
        if (v == null) {
            throw new BizException(ErrorCode.PARAM_INVALID,
                    "缺少参数：" + kind + "（或兼容写法 value）");
        }
        return v;
    }
}
