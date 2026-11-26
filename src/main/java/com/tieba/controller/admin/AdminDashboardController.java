package com.tieba.controller.admin;

import com.tieba.annotation.RequireAdmin;
import com.tieba.common.Result;
import com.tieba.dto.vo.DashboardVO;
import com.tieba.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据看板（UC82）。
 *
 * <p>累计值优先读 {@code tb_statistics}（定时任务 T13 每天凌晨写入），
 * 当天尚未生成统计行时按规约的兜底数据源实时查询。
 */
@Tag(name = "26 后台-数据看板", description = "运营数据与趋势")
@RestController
@RequestMapping("/api/v1/admin/dashboard")
@RequireAdmin
@RequiredArgsConstructor
public class AdminDashboardController {

    private final DashboardService dashboardService;

    @Operation(summary = "查看数据看板（UC82）",
            description = "返回累计用户/吧/帖子/回复数、当日新增与活跃用户、最近 30 天趋势（供 ECharts 画图）")
    @GetMapping
    public Result<DashboardVO> dashboard() {
        return Result.ok(dashboardService.dashboard());
    }
}
