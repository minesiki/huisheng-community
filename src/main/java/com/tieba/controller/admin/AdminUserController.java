package com.tieba.controller.admin;

import com.tieba.annotation.Log;
import com.tieba.annotation.RequireAdmin;
import com.tieba.common.PageResult;
import com.tieba.common.Result;
import com.tieba.dto.request.UserSaveReq;
import com.tieba.dto.vo.UserAdminVO;
import com.tieba.service.AdminUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 后台用户管理（UC50–UC57）。全部需要全局管理员身份。 */
@Tag(name = "20 后台-用户管理", description = "用户列表/搜索/增删改/封禁/解封/重置密码")
@RestController
@RequestMapping("/api/v1/admin/users")
@RequireAdmin
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;

    @Operation(summary = "查看用户列表（UC50）")
    @GetMapping
    public Result<PageResult<UserAdminVO>> list(@RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer size) {
        return Result.ok(adminUserService.page(null, page, size));
    }

    @Operation(summary = "搜索用户（UC51）", description = "按用户名或昵称模糊匹配")
    @GetMapping("/search")
    public Result<PageResult<UserAdminVO>> search(@RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) Integer page,
                                                  @RequestParam(required = false) Integer size) {
        return Result.ok(adminUserService.page(keyword, page, size));
    }

    @Operation(summary = "新增用户（UC52）", description = "密码 BCrypt 入库；用户名重复返回 409/10300")
    @Log(module = "用户管理", operation = "新增用户", saveParam = false)
    @PostMapping
    public Result<String> create(@Valid @RequestBody UserSaveReq req) {
        return Result.ok(adminUserService.create(req));
    }

    @Operation(summary = "编辑用户（UC53）", description = "密码留空表示不修改；不能取消自己的管理员身份")
    @Log(module = "用户管理", operation = "编辑用户", saveParam = false)
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody UserSaveReq req) {
        adminUserService.update(id, req);
        return Result.ok();
    }

    @Operation(summary = "删除用户（UC54）", description = "逻辑删除；不能删除自己，返回 409/10311")
    @Log(module = "用户管理", operation = "删除用户")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        adminUserService.delete(id);
        return Result.ok();
    }

    @Operation(summary = "封禁用户（UC55）",
            description = "不能封禁自己；封禁只拦登录与发言，历史帖子保留可见")
    @Log(module = "用户管理", operation = "封禁用户")
    @PutMapping("/{id}/ban")
    public Result<Void> ban(@PathVariable Long id) {
        adminUserService.ban(id);
        return Result.ok();
    }

    @Operation(summary = "解封用户（UC56）")
    @Log(module = "用户管理", operation = "解封用户")
    @PutMapping("/{id}/unban")
    public Result<Void> unban(@PathVariable Long id) {
        adminUserService.unban(id);
        return Result.ok();
    }

    @Operation(summary = "重置用户密码（UC57）",
            description = "返回初始密码（仅此一次展示）；审计日志只记录操作人，不记录明文密码")
    @Log(module = "用户管理", operation = "重置密码", saveParam = false)
    @PutMapping("/{id}/reset-password")
    public Result<Map<String, Object>> resetPassword(@PathVariable Long id) {
        return Result.ok(adminUserService.resetPassword(id));
    }
}
