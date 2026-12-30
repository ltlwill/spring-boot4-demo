package com.fourdspace.admin.controller.dashboard;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.dto.dashboard.DashboardOverviewVO;
import com.fourdspace.admin.service.dashboard.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@SaCheckLogin
@Tag(name = "仪表盘", description = "概览统计")
@RestController
@RequestMapping("/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @Operation(summary = "仪表盘概览数据")
    @GetMapping("/overview")
    public R<DashboardOverviewVO> overview() {
        return R.ok(dashboardService.overview());
    }
}
