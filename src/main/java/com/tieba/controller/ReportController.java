package com.tieba.controller;

import com.tieba.annotation.RequireLogin;
import com.tieba.common.Result;
import com.tieba.dto.request.CreateReportReq;
import com.tieba.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 举报提交（UC40）。
 *
 * <p>吧主查看/处理本吧举报在 {@code /boards/{boardId}/reports}；
 * 管理员处理全站举报在 {@code /admin/reports}。
 */
@Tag(name = "10 举报", description = "普通用户提交举报")
@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @Operation(summary = "举报帖子或回复（UC40）",
            description = "targetType：1帖子 2回复；重复举报同一内容返回 400")
    @RequireLogin
    @PostMapping
    public Result<Void> create(@Valid @RequestBody CreateReportReq req) {
        reportService.create(req);
        return Result.ok();
    }
}
