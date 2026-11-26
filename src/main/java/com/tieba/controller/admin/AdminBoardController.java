package com.tieba.controller.admin;

import com.tieba.annotation.Log;
import com.tieba.annotation.RequireAdmin;
import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.Result;
import com.tieba.dto.request.AssignOwnerReq;
import com.tieba.dto.request.BoardSaveReq;
import com.tieba.dto.request.RejectApplyReq;
import com.tieba.dto.vo.BoardApplyVO;
import com.tieba.entity.Board;
import com.tieba.service.AdminBoardService;
import com.tieba.service.BoardApplyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 后台吧管理（UC58–UC63）与建吧申请审核（UC64–UC66）。 */
@Tag(name = "21 后台-吧与建吧审核", description = "吧增删改、任命/撤销吧主、建吧申请审核")
@RestController
@RequestMapping("/api/v1/admin")
@RequireAdmin
@RequiredArgsConstructor
public class AdminBoardController {

    private final AdminBoardService adminBoardService;
    private final BoardApplyService boardApplyService;

    // ---------------- UC58–UC63 ----------------

    @Operation(summary = "查看吧列表（UC58）")
    @GetMapping("/boards")
    public Result<PageResult<Board>> list(@RequestParam(required = false) Integer page,
                                          @RequestParam(required = false) Integer size) {
        return Result.ok(adminBoardService.page(page, size));
    }

    @Operation(summary = "新增吧（UC59）", description = "后台直接建吧，不设吧主（可后续 UC62 任命）")
    @Log(module = "吧管理", operation = "新增吧")
    @PostMapping("/boards")
    public Result<String> create(@Valid @RequestBody BoardSaveReq req) {
        return Result.ok(adminBoardService.create(req));
    }

    @Operation(summary = "编辑吧（UC60）")
    @Log(module = "吧管理", operation = "编辑吧")
    @PutMapping("/boards/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody BoardSaveReq req) {
        adminBoardService.update(id, req);
        return Result.ok();
    }

    @Operation(summary = "删除吧（UCx1`61）", description = "逻辑删除")
    @Log(module = "吧管理", operation = "删除吧")
    @DeleteMapping("/boards/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        adminBoardService.delete(id);
        return Result.ok();
    }

    @Operation(summary = "任命吧主（UC62）",
            description = "该用户可能早已关注该吧，服务端用 upsert 语义处理；该吧已有吧主返回 409/10307")
    @Log(module = "吧管理", operation = "任命吧主")
    @PutMapping("/boards/{id}/owner")
    public Result<Void> assignOwner(@PathVariable Long id, @Valid @RequestBody AssignOwnerReq req) {
        adminBoardService.assignOwner(id, parseId(req.getUserId()));
        return Result.ok();
    }

    @Operation(summary = "撤销吧主（UC63）", description = "降为普通成员，不删除其关注关系")
    @Log(module = "吧管理", operation = "撤销吧主")
    @DeleteMapping("/boards/{id}/owner")
    public Result<Void> removeOwner(@PathVariable Long id) {
        adminBoardService.removeOwner(id);
        return Result.ok();
    }

    // ---------------- UC64–UC66 建吧申请审核 ----------------

    @Operation(summary = "查看建吧申请列表（UC64）",
            description = "status 不传表示全部；0待审核 1已通过 2已驳回；按提交时间正序（先来先审）")
    @GetMapping("/board-applies")
    public Result<PageResult<BoardApplyVO>> applies(@RequestParam(required = false) Integer status,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer size) {
        return Result.ok(boardApplyService.adminPage(status, page, size));
    }

    @Operation(summary = "审核通过建吧申请（UC65）",
            description = "一个事务内：锁申请单 → 校验吧名 → 建吧 → 申请人成为吧主 → 更新申请单 → 通知")
    @Log(module = "建吧审核", operation = "审核通过")
    @PutMapping("/board-applies/{id}/approve")
    public Result<Map<String, Object>> approve(@PathVariable Long id) {
        return Result.ok(boardApplyService.approve(id));
    }

    @Operation(summary = "审核驳回建吧申请（UC66）", description = "需填驳回原因，申请人会收到含原因的通知")
    @Log(module = "建吧审核", operation = "审核驳回")
    @PutMapping("/board-applies/{id}/reject")
    public Result<Void> reject(@PathVariable Long id, @Valid @RequestBody RejectApplyReq req) {
        boardApplyService.reject(id, req.getRejectReason());
        return Result.ok();
    }

    private Long parseId(String raw) {
        try {
            return Long.valueOf(raw.trim());
        } catch (Exception e) {
            throw ErrorCode.PARAM_INVALID.toException("用户 ID 不合法");
        }
    }
}
