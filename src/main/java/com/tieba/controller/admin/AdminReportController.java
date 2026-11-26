package com.tieba.controller.admin;

import com.tieba.annotation.Log;
import com.tieba.annotation.RequireAdmin;
import com.tieba.common.PageResult;
import com.tieba.common.Result;
import com.tieba.dto.request.HandleReportReq;
import com.tieba.dto.vo.ReportVO;
import com.tieba.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 后台举报处理（UC74–UC76）。
 *
 * <p>与吧主的 UC48 区别：管理员可处理<b>任意吧</b>的举报，数据范围不限制。
 */
@Tag(name = "23 后台-举报管理", description = "全站举报列表与处理")
@RestController
@RequestMapping("/api/v1/admin/reports")
@RequireAdmin
@RequiredArgsConstructor
public class AdminReportController {

    private final ReportService reportService;

    @Operation(summary = "查看举报列表（UC74）", description = "status 不传表示全部；0待处理 1举报成立 2已驳回")
    @GetMapping
    public Result<PageResult<ReportVO>> list(@RequestParam(required = false) Integer status,
                                             @RequestParam(required = false) Integer page,
                                             @RequestParam(required = false) Integer size) {
        return Result.ok(reportService.adminPage(status, page, size));
    }

    @Operation(summary = "处理举报-举报成立（UC75）",
            description = "同时逻辑删除被举报内容，并通知举报人；已被处理返回 409/10313")
    @Log(module = "举报管理", operation = "举报成立")
    @PutMapping("/{id}/accept")
    public Result<Void> accept(@PathVariable Long id, @RequestBody(required = false) HandleReportReq req) {
        reportService.handleByAdmin(id, true, req == null ? null : req.getRemark());
        return Result.ok();
    }

    @Operation(summary = "驳回举报（UC76）", description = "需填处理说明，会通知举报人")
    @Log(module = "举报管理", operation = "驳回举报")
    @PutMapping("/{id}/reject")
    public Result<Void> reject(@PathVariable Long id, @RequestBody(required = false) HandleReportReq req) {
        reportService.handleByAdmin(id, false, req == null ? null : req.getRemark());
        return Result.ok();
    }
}
