package com.tieba.controller;

import com.tieba.annotation.RequireLogin;
import com.tieba.common.Result;
import com.tieba.service.InteractionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 互动：点赞、踩、收藏（UC30–UC35）。
 *
 * <p><b>全部接口幂等</b>：重复点赞、重复取消都返回成功（docs/03 §1.4 幂等约定），
 * 因此前端不需要额外防抖。
 */
@Tag(name = "08 互动", description = "点赞/踩/收藏，全部幂等")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class InteractionController {

    private final InteractionService interactionService;

    @Operation(summary = "点赞帖子（UC30）", description = "幂等；与踩互斥")
    @RequireLogin
    @PostMapping("/posts/{id}/like")
    public Result<Void> likePost(@PathVariable Long id) {
        interactionService.likePost(id);
        return Result.ok();
    }

    @Operation(summary = "取消点赞帖子（UC31）", description = "幂等")
    @RequireLogin
    @DeleteMapping("/posts/{id}/like")
    public Result<Void> unlikePost(@PathVariable Long id) {
        interactionService.unlikePost(id);
        return Result.ok();
    }

    @Operation(summary = "踩帖子（UC32）", description = "与点赞互斥")
    @RequireLogin
    @PostMapping("/posts/{id}/dislike")
    public Result<Void> dislikePost(@PathVariable Long id) {
        interactionService.dislikePost(id);
        return Result.ok();
    }

    @Operation(summary = "收藏帖子（UC33）", description = "幂等")
    @RequireLogin
    @PostMapping("/posts/{id}/collect")
    public Result<Void> collectPost(@PathVariable Long id) {
        interactionService.collectPost(id);
        return Result.ok();
    }

    @Operation(summary = "取消收藏（UC34）", description = "幂等")
    @RequireLogin
    @DeleteMapping("/posts/{id}/collect")
    public Result<Void> uncollectPost(@PathVariable Long id) {
        interactionService.uncollectPost(id);
        return Result.ok();
    }

    @Operation(summary = "点赞回复（UC35）", description = "幂等")
    @RequireLogin
    @PostMapping("/replies/{id}/like")
    public Result<Void> likeReply(@PathVariable Long id) {
        interactionService.likeReply(id);
        return Result.ok();
    }
}
