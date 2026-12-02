package rv.trading.strategy.portal.web;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.portal.dto.request.AlgotradingRequest;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.service.BrokerClientService;
import rv.trading.strategy.portal.service.InstrumentPairService;
import rv.trading.strategy.portal.service.StrategyService;
import rv.trading.strategy.portal.service.TimeframeService;

@Controller
public class AlgotradingController {
    private final AlgotradingService algotradingService;

    private final BrokerClientService brokerClientService;

    private final StrategyService strategyService;

    private final InstrumentPairService instrumentPairService;

    private final TimeframeService timeframeService;

    public AlgotradingController(AlgotradingService algotradingService,
                                 BrokerClientService brokerClientService,
                                 StrategyService strategyService,
                                 InstrumentPairService instrumentPairService,
                                 TimeframeService timeframeService) {
        this.algotradingService = algotradingService;
        this.brokerClientService = brokerClientService;
        this.strategyService = strategyService;
        this.instrumentPairService = instrumentPairService;
        this.timeframeService = timeframeService;
    }

    @GetMapping("/bots")
    public String bots(@AuthenticationPrincipal PortalUserPrincipal principal, Model model) {
        populate(principal.id(), model);
        return "bots";
    }

    @PostMapping("/bots")
    public String create(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @Valid @ModelAttribute AlgotradingRequest request,
                         Model model) {
        algotradingService.create(principal.id(), request);
        return refreshRows(principal.id(), model);
    }

    @PostMapping("/bots/{id}")
    public String update(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @PathVariable long id,
                         @Valid @ModelAttribute AlgotradingRequest request,
                         Model model) {
        algotradingService.update(principal.id(), id, request);
        return refreshRows(principal.id(), model);
    }

    @PostMapping("/bots/{id}/start")
    public String start(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable long id, Model model) {
        algotradingService.start(principal.id(), id);
        return refreshRows(principal.id(), model);
    }

    @PostMapping("/bots/{id}/stop")
    public String stop(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable long id, Model model) {
        algotradingService.stop(principal.id(), id);
        return refreshRows(principal.id(), model);
    }

    @PostMapping("/bots/{id}/reload-params")
    public String reload(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable long id, Model model) {
        algotradingService.reloadParameters(principal.id(), id);
        return refreshRows(principal.id(), model);
    }

    @PostMapping("/bots/{id}/delete")
    public String delete(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable long id, Model model) {
        algotradingService.delete(principal.id(), id);
        return refreshRows(principal.id(), model);
    }

    private String refreshRows(long userId, Model model) {
        populate(userId, model);
        return "bots :: botRows";
    }

    private void populate(long userId, Model model) {
        model.addAttribute("bots", algotradingService.list(userId));
        model.addAttribute("accounts", brokerClientService.list(userId));
        model.addAttribute("strategies", strategyService.list(userId));
        model.addAttribute("instrumentPairs", instrumentPairService.list().stream()
                .filter(pair -> pair.active()).toList());
        model.addAttribute("timeframes", timeframeService.list());
        model.addAttribute("directionModes", DirectionMode.values());
        model.addAttribute("sizingModes", SizingMode.values());
    }
}
