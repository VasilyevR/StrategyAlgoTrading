package rv.trading.strategy.portal.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rv.trading.strategy.contracts.dto.internal.OrderView;
import rv.trading.strategy.contracts.dto.internal.PageResponse;
import rv.trading.strategy.contracts.dto.internal.PositionView;
import rv.trading.strategy.contracts.dto.internal.SignalView;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.TradingEngineDashboardService;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private final TradingEngineDashboardService dashboardService;

    public DashboardController(TradingEngineDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/positions")
    public List<PositionView> positions(@AuthenticationPrincipal PortalUserPrincipal principal,
                                        @RequestParam(required = false) PositionStatus status) {
        return dashboardService.positions(principal.id(), status);
    }

    @GetMapping("/orders")
    public PageResponse<OrderView> orders(@AuthenticationPrincipal PortalUserPrincipal principal,
                                          @RequestParam(defaultValue = "0") @Min(0) int page,
                                          @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return dashboardService.orders(principal.id(), page, size);
    }

    @GetMapping("/algotradings/{id}/signals")
    public PageResponse<SignalView> signals(@AuthenticationPrincipal PortalUserPrincipal principal,
                                            @PathVariable @Positive long id,
                                            @RequestParam(defaultValue = "0") @Min(0) int page,
                                            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return dashboardService.signals(principal.id(), id, page, size);
    }
}
