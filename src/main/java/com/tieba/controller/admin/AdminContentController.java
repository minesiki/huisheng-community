package com.tieba.controller.admin;

import com.tieba.annotation.Log;
import com.tieba.annotation.RequireAdmin;
import com.tieba.common.PageResult;
import com.tieba.common.Result;
import com.tieba.dto.request.BatchIdsReq;
import com.tieba.dto.vo.PostListVO;
import com.tieba.dto.vo.ReplyVO;
import com.tieba.service.AdminContentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** 后台内容管理（UC67–UC73 + T12 导出）。 */
@Tag(name = "22 后台-内容管理", description = "帖子/回复管理、恢复、批量删除、导出")
@RestController
@RequestMapping("/api/v1/admin")
@RequireAdmin
@RequiredArgsConstructor
public class AdminContentController {

    private final AdminContentService adminContentService;

    // ---------------- UC67 / UC68 ----------------

    @Operation(summary = "帖子列表与多条件筛选（UC67/UC68）",
            description = "boardId / userId / keyword / isDeleted 均为可选筛选条件；后台列表包含已删除的帖子")
    @GetMapping("/posts")
    public Result<PageResult<PostListVO>> posts(@RequestParam(required = false) Long boardId,
                                                @RequestParam(required = false) Long userId,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) Integer isDeleted,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer size) {
        return Result.ok(adminContentService.postPage(boardId, userId, keyword, isDeleted, page, size));
    }

    // ---------------- 导出必须在 /{id} 之前声明顺序上无歧义，因为不存在 GET /admin/posts/{id} ----------------

    @Operation(summary = "导出帖子（T12）",
            description = "CSV 格式（带 UTF-8 BOM，Excel 可直接打开），单次最多 5000 行")
    @GetMapping("/posts/export")
    public ResponseEntity<Resource> exportPosts(@RequestParam(required = false) Long boardId,
                                                @RequestParam(required = false) Long userId,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) Integer isDeleted) {
        byte[] data = adminContentService.exportPostsCsv(boardId, userId, keyword, isDeleted);
        String filename = "posts-" + java.time.LocalDate.now() + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(new ByteArrayResource(data));
    }

    // ---------------- UC69 / UC70 / UC71 ----------------

    @Operation(summary = "删除帖子（UC69）", description = "逻辑删除 + 吧计数 -1 + 通知作者")
    @Log(module = "帖子管理", operation = "删除帖子")
    @DeleteMapping("/posts/{id}")
    public Result<Void> deletePost(@PathVariable Long id) {
        adminContentService.deletePost(id);
        return Result.ok();
    }

    @Operation(summary = "恢复帖子（UC70）", description = "把逻辑删除的帖子置回正常；图片记录未删，恢复后仍在")
    @Log(module = "帖子管理", operation = "恢复帖子")
    @PutMapping("/posts/{id}/restore")
    public Result<Void> restorePost(@PathVariable Long id) {
        adminContentService.restorePost(id);
        return Result.ok();
    }

    @Operation(summary = "批量删除帖子（UC71）",
            description = "全成全败：任一 ID 无效则整体拒绝并指明是哪个 ID，不做部分成功；单次最多 100 条")
    @Log(module = "帖子管理", operation = "批量删除帖子")
    @PostMapping("/posts/batch-delete")
    public Result<Integer> batchDeletePosts(@Valid @RequestBody BatchIdsReq req) {
        return Result.ok(adminContentService.batchDeletePosts(req.getIds()));
    }

    // ---------------- UC72 / UC73 ----------------

    @Operation(summary = "回复列表（UC72）")
    @GetMapping("/replies")
    public Result<PageResult<ReplyVO>> replies(@RequestParam(required = false) Long postId,
                                               @RequestParam(required = false) Integer isDeleted,
                                               @RequestParam(required = false) Integer page,
                                               @RequestParam(required = false) Integer size) {
        return Result.ok(adminContentService.replyPage(postId, isDeleted, page, size));
    }

    @Operation(summary = "删除回复（UC73）", description = "逻辑删除；一级回复会同步扣减帖子回复数")
    @Log(module = "回复管理", operation = "删除回复")
    @DeleteMapping("/replies/{id}")
    public Result<Void> deleteReply(@PathVariable Long id) {
        adminContentService.deleteReply(id);
        return Result.ok();
    }
}
