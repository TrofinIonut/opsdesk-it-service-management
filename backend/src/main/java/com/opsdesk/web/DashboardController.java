package com.opsdesk.web;

import com.opsdesk.dto.DashboardSummary;
import com.opsdesk.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@SecurityRequirement(name = "cookieAuth")
@Tag(name = "Dashboard", description = "Aggregated metrics computed from live data")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    @Operation(summary = "Aggregated dashboard for the current user (role-aware).")
    public DashboardSummary get() {
        return dashboardService.build();
    }
}
