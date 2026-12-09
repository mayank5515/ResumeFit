package com.resumefit.dashboard;

import com.resumefit.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;
    private final CurrentUser currentUser;

    @GetMapping("/api/dashboard")
    public DashboardService.Dashboard dashboard() {
        return dashboardService.get(currentUser.id());
    }
}
