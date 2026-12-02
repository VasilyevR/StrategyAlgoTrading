package rv.trading.strategy.portal.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import rv.trading.strategy.contracts.dto.internal.PageResponse;
import rv.trading.strategy.contracts.dto.internal.SignalView;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.service.TradingEngineDashboardService;

import java.util.List;

@Validated
@Controller
public class DashboardController {
    private static final int PAGE_SIZE = 20;

    private final TradingEngineDashboardService dashboardService;

    private final AlgotradingService algotradingService;

    public DashboardController(TradingEngineDashboardService dashboardService,
                               AlgotradingService algotradingService) {
        this.dashboardService = dashboardService;
        this.algotradingService = algotradingService;
    }

    @GetMapping("/")
    public String root() {
        return "redirect:/dashboard";
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal PortalUserPrincipal principal,
                            @RequestParam(defaultValue = "0") @Min(0) int page,
                            @RequestParam(required = false) Long botId,
                            Model model) {
        long userId = principal.id();
        model.addAttribute("openPositions", dashboardService.positions(userId, PositionStatus.OPEN));
        model.addAttribute("closedPositions", dashboardService.positions(userId, PositionStatus.CLOSED));
        model.addAttribute("orders", dashboardService.orders(userId, page, PAGE_SIZE));
        model.addAttribute("bots", algotradingService.list(userId));
        model.addAttribute("selectedBotId", botId);
        model.addAttribute("signals", signals(userId, botId, page));
        model.addAttribute("page", page);
        return "dashboard";
    }

    @GetMapping("/dashboard/positions")
    public String positions(@AuthenticationPrincipal PortalUserPrincipal principal,
                            @RequestParam PositionStatus status,
                            Model model) {
        model.addAttribute("positions", dashboardService.positions(principal.id(), status));
        model.addAttribute("positionStatus", status);
        return "dashboard :: positionsTable";
    }

    @GetMapping("/dashboard/orders")
    public String orders(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @RequestParam(defaultValue = "0") @Min(0) int page,
                         @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size,
                         Model model) {
        model.addAttribute("orders", dashboardService.orders(principal.id(), page, size));
        model.addAttribute("page", page);
        return "dashboard :: ordersTable";
    }

    @GetMapping("/dashboard/signals")
    public String signals(@AuthenticationPrincipal PortalUserPrincipal principal,
                          @RequestParam(required = false) Long botId,
                          @RequestParam(defaultValue = "0") @Min(0) int page,
                          @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size,
                          Model model) {
        model.addAttribute("signals", signals(principal.id(), botId, page, size));
        model.addAttribute("page", page);
        return "dashboard :: signalsTable";
    }

    private PageResponse<SignalView> signals(long userId, Long botId, int page) {
        return signals(userId, botId, page, PAGE_SIZE);
    }

    private PageResponse<SignalView> signals(long userId, Long botId, int page, int size) {
        if (botId == null) {
            return new PageResponse<>(List.of(), page, size, 0, 0);
        }
        return dashboardService.signals(userId, botId, page, size);
    }
}
