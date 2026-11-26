package com.tieba.controller.admin;

import com.tieba.annotation.Log;
import com.tieba.annotation.RequireAdmin;
import com.tieba.common.PageResult;
import com.tieba.common.Result;
import com.tieba.dto.request.SensitiveWordReq;
import com.tieba.entity.SensitiveWord;
import com.tieba.service.SensitiveWordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 敏感词管理（UC77–UC80）。
 *
 * <p>增删改之后服务端会<b>自动重建 Trie</b>，新词立即生效。
 * 本表用物理删除（有 uk_word 唯一键，逻辑删除会导致"删掉再加回来"冲突）。
 */
@Tag(name = "24 后台-敏感词管理", description = "敏感词库增删改查")
@RestController
@RequestMapping("/api/v1/admin/sensitive-words")
@RequireAdmin
@RequiredArgsConstructor
public class AdminSensitiveWordController {

    private final SensitiveWordService sensitiveWordService;

    @Operation(summary = "查看敏感词（UC77）")
    @GetMapping
    public Result<PageResult<SensitiveWord>> list(@RequestParam(required = false) Integer page,
                                                 @RequestParam(required = false) Integer size) {
        return Result.ok(sensitiveWordService.page(page, size));
    }

    @Operation(summary = "新增敏感词（UC78）", description = "新增后立即重建 Trie；词已存在返回 400")
    @Log(module = "敏感词管理", operation = "新增敏感词")
    @PostMapping
    public Result<String> create(@Valid @RequestBody SensitiveWordReq req) {
        return Result.ok(sensitiveWordService.create(req.getWord()));
    }

    @Operation(summary = "编辑敏感词（UC79）")
    @Log(module = "敏感词管理", operation = "编辑敏感词")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody SensitiveWordReq req) {
        sensitiveWordService.update(id, req.getWord());
        return Result.ok();
    }

    @Operation(summary = "删除敏感词（UC80）", description = "物理删除 + 重建 Trie")
    @Log(module = "敏感词管理", operation = "删除敏感词")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        sensitiveWordService.delete(id);
        return Result.ok();
    }
}
