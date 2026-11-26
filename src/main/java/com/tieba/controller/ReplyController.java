package com.tieba.controller;

import com.tieba.annotation.RequireLogin;
import com.tieba.common.PageResult;
import com.tieba.common.Result;
import com.tieba.dto.request.CreateReplyReq;
import com.tieba.dto.vo.ReplyVO;
import com.tieba.service.ReplyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 回复（UC26–UC29）。
 *
 * <p>UC26 一级回复、UC27 楼中楼、UC28 @提及 <b>三个用例共用一个接口</b>，
 * 靠 {@code parentId} 与内容中的 {@code @昵称} 区分：
 * 三者都是"往帖子里写一条回复"，只是父级与内容不同，合并后只需一套校验、
 * 事务与敏感词过滤逻辑。用例层面仍是 3 个独立用例（见 docs/03 §2.3 说明）。
 */
@Tag(name = "07 回复", description = "发表回复、楼中楼、@提及、删除自己的回复")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ReplyController {

    private final ReplyService replyService;

    @Operation(summary = "发表回复（UC26/UC27/UC28）",
            description = "parentId 为空=一级回复（占楼层）；填一级回复 ID=楼中楼；填二级回复 ID 会自动上溯到一级父级")
    @RequireLogin
    @PostMapping("/posts/{postId}/replies")
    public Result<ReplyVO> create(@PathVariable Long postId, @Valid @RequestBody CreateReplyReq req) {
        return Result.ok(replyService.create(postId, req));
    }

    @Operation(summary = "一级回复列表（UC06）",
            description = "sort=floor（默认，按楼层升序）/ hot（按点赞数倒序，点赞数相同时按楼层）；"
                    + "帖子页用 sort=hot&size=3 展示点赞最高的三条")
    @GetMapping("/posts/{postId}/replies")
    public Result<PageResult<ReplyVO>> list(@PathVariable Long postId,
                                            @RequestParam(required = false) String sort,
                                            @RequestParam(required = false) Integer page,
                                            @RequestParam(required = false) Integer size) {
        return Result.ok(replyService.page(postId, page, size, sort));
    }

    @Operation(summary = "楼中楼列表（UC06）", description = "按时间升序，最多 50 条；floorNo 恒为 null")
    @GetMapping("/replies/{id}/children")
    public Result<List<ReplyVO>> children(@PathVariable Long id) {
        return Result.ok(replyService.children(id));
    }

    @Operation(summary = "删除自己的回复（UC29）", description = "逻辑删除，仅作者本人")
    @RequireLogin
    @DeleteMapping("/replies/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        replyService.deleteOwn(id);
        return Result.ok();
    }
}
