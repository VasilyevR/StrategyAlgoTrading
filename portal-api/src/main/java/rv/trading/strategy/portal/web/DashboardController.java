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
import rv.trading.strategy.contracts.dto.internal.OrderView;
import rv.trading.strategy.contracts.dto.internal.SignalView;
import rv.trading.strategy.contracts.dto.internal.PositionView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.portal.dto.dashboard.AccountMode;
import rv.trading.strategy.portal.dto.dashboard.DashboardData;
import rv.trading.strategy.portal.dto.dashboard.DashboardOrdersData;
import rv.trading.strategy.portal.dto.dashboard.DashboardPositionsData;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.service.TradingEngineDashboardService;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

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
                            @RequestParam(required = false) String mode,
                            @RequestParam(required = false) String broker,
                            Model model) {
        long userId = principal.id();
        AccountMode requestedMode = AccountMode.parse(mode);
        BrokerCode requestedBroker = TradingEngineDashboardService.parseBroker(broker);
        DashboardData dashboard =
                dashboardService.dashboard(userId, botId, page, PAGE_SIZE, requestedMode, requestedBroker);
        Set<Long> activeClientIds = Set.copyOf(dashboard.clientIds());
        List<AlgotradingView> bots = algotradingService.list(userId, true).stream()
                .filter(bot -> activeClientIds.contains(bot.brokerClientId()))
                .toList();
        model.addAttribute("openPositions", dashboard.openPositions());
        model.addAttribute("closedPositions", dashboard.closedPositions());
        model.addAttribute("orders", dashboard.orders());
        model.addAttribute("bots", bots);
        model.addAttribute("selectedBotId", dashboard.selectedBotId());
        model.addAttribute("signals", dashboard.signals());
        model.addAttribute("engineOffline", dashboard.engineOffline());
        model.addAttribute("page", page);
        model.addAttribute("activeMode", dashboard.activeMode());
        model.addAttribute("hasRealAccounts", dashboard.hasRealAccounts());
        model.addAttribute("hasDemoAccounts", dashboard.hasDemoAccounts());
        model.addAttribute("availableBrokers", dashboard.availableBrokers());
        model.addAttribute("selectedBroker", dashboard.selectedBroker());
        model.addAttribute("pnlSummaries", dashboard.pnlSummaries());
        model.addAttribute("accountLabels", dashboard.accountLabels());
        model.addAttribute("instrumentPairLabels", instrumentPairLabels(
                dashboard.openPositions(), dashboard.closedPositions(), dashboard.orders().content()));
        return "dashboard";
    }

    @GetMapping("/dashboard/positions")
    public String positions(@AuthenticationPrincipal PortalUserPrincipal principal,
                            @RequestParam PositionStatus status,
                            @RequestParam(required = false) String mode,
                            @RequestParam(required = false) String broker,
                            Model model) {
        AccountMode requestedMode = AccountMode.parse(mode);
        BrokerCode requestedBroker = TradingEngineDashboardService.parseBroker(broker);
        DashboardPositionsData data =
                dashboardService.positions(principal.id(), status, requestedMode, requestedBroker);
        model.addAttribute("positions", data.positions());
        model.addAttribute("positionStatus", status);
        model.addAttribute("accountLabels", data.accountLabels());
        model.addAttribute("instrumentPairLabels", dashboardService.instrumentPairLabels(
                data.positions().stream().map(PositionView::instrumentPairId).toList()));
        return "dashboard :: positionsTable";
    }

    @GetMapping("/dashboard/orders")
    public String orders(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @RequestParam(defaultValue = "0") @Min(0) int page,
                         @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size,
                         @RequestParam(required = false) String mode,
                         @RequestParam(required = false) String broker,
                         Model model) {
        AccountMode requestedMode = AccountMode.parse(mode);
        BrokerCode requestedBroker = TradingEngineDashboardService.parseBroker(broker);
        DashboardOrdersData data =
                dashboardService.orders(principal.id(), page, size, requestedMode, requestedBroker);
        model.addAttribute("orders", data.orders());
        model.addAttribute("page", page);
        model.addAttribute("activeMode", data.activeMode());
        model.addAttribute("selectedBroker", data.selectedBroker());
        model.addAttribute("accountLabels", data.accountLabels());
        model.addAttribute("instrumentPairLabels", dashboardService.instrumentPairLabels(
                data.orders().content().stream().map(OrderView::instrumentPairId).toList()));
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

    private PageResponse<SignalView> signals(long userId, Long botId, int page, int size) {
        if (botId == null) {
            return new PageResponse<>(List.of(), page, size, 0, 0);
        }
        return dashboardService.signals(userId, botId, page, size);
    }

    private Map<Long, String> instrumentPairLabels(List<PositionView> openPositions,
                                                   List<PositionView> closedPositions,
                                                   List<OrderView> orders) {
        List<Long> pairIds = Stream.concat(
                        Stream.concat(openPositions.stream(), closedPositions.stream())
                                .map(PositionView::instrumentPairId),
                        orders.stream().map(OrderView::instrumentPairId))
                .distinct()
                .toList();
        return dashboardService.instrumentPairLabels(pairIds);
    }
}
