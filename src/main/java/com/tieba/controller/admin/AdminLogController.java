package com.tieba.controller.admin;

import com.tieba.annotation.RequireAdmin;
import com.tieba.common.PageResult;
import com.tieba.common.Result;
import com.tieba.dto.vo.OperationLogVO;
import com.tieba.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 操作日志查询（UC81）。日志由 AOP 切面（T11）自动写入，只增不改不删。 */
@Tag(name = "25 后台-操作日志", description = "审计日志查询")
@RestController
@RequestMapping("/api/v1/admin/logs")
@RequireAdmin
@RequiredArgsConstructor
public class AdminLogController {

    private final DashboardService dashboardService;

    @Operation(summary = "查看操作日志（UC81）", description = "adminId / module 可选筛选")
    @GetMapping
    public Result<PageResult<OperationLogVO>> list(@RequestParam(required = false) Long adminId,
                                                   @RequestParam(required = false) String module,
                                                   @RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size) {
        return Result.ok(dashboardService.logs(adminId, module, page, size));
    }
}
