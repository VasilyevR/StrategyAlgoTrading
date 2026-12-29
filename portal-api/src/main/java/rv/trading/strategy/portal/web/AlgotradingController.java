package rv.trading.strategy.portal.web;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import rv.trading.strategy.contracts.dto.internal.BotKellyRiskView;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.portal.dto.request.AlgotradingParametersRequest;
import rv.trading.strategy.portal.dto.request.AlgotradingRequest;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.dto.view.BrokerClientView;
import rv.trading.strategy.portal.dto.view.InstrumentPairView;
import rv.trading.strategy.portal.dto.view.StrategyView;
import rv.trading.strategy.portal.dto.view.TimeframeView;
import rv.trading.strategy.portal.mapper.BrokerClientMapper;
import rv.trading.strategy.portal.mapper.InstrumentPairMapper;
import rv.trading.strategy.portal.mapper.StrategyMapper;
import rv.trading.strategy.portal.mapper.TimeframeMapper;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.service.BotOrchestratorService;
import rv.trading.strategy.portal.service.BrokerClientService;
import rv.trading.strategy.portal.service.InstrumentPairService;
import rv.trading.strategy.portal.service.StrategyService;
import rv.trading.strategy.portal.service.TimeframeService;

import java.util.List;

@Controller
public class AlgotradingController {
    private final AlgotradingService algotradingService;

    private final BrokerClientService brokerClientService;

    private final StrategyService strategyService;

    private final InstrumentPairService instrumentPairService;

    private final TimeframeService timeframeService;

    private final BotOrchestratorService botOrchestratorService;

    private final BrokerClientMapper brokerClientMapper;

    private final StrategyMapper strategyMapper;

    private final InstrumentPairMapper instrumentPairMapper;

    private final TimeframeMapper timeframeMapper;

    private final List<Integer> leverageOptions;

    public AlgotradingController(AlgotradingService algotradingService,
                                 BrokerClientService brokerClientService,
                                 StrategyService strategyService,
                                 InstrumentPairService instrumentPairService,
                                 TimeframeService timeframeService,
                                 BotOrchestratorService botOrchestratorService,
                                 BrokerClientMapper brokerClientMapper,
                                 StrategyMapper strategyMapper,
                                 InstrumentPairMapper instrumentPairMapper,
                                 TimeframeMapper timeframeMapper,
                                 @Value("${portal.trading.leverage-options:1,2,3,5,10}") List<Integer> leverageOptions) {
        this.algotradingService = algotradingService;
        this.brokerClientService = brokerClientService;
        this.strategyService = strategyService;
        this.instrumentPairService = instrumentPairService;
        this.timeframeService = timeframeService;
        this.botOrchestratorService = botOrchestratorService;
        this.brokerClientMapper = brokerClientMapper;
        this.strategyMapper = strategyMapper;
        this.instrumentPairMapper = instrumentPairMapper;
        this.timeframeMapper = timeframeMapper;
        this.leverageOptions = leverageOptions;
    }

    @GetMapping("/bots")
    public String bots(@AuthenticationPrincipal PortalUserPrincipal principal,
                       @RequestParam(name = "showArchived", defaultValue = "false") boolean showArchived,
                       Model model) {
        populate(principal.id(), showArchived, model);
        return "bots";
    }

    @PostMapping("/bots")
    public String create(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @Valid @ModelAttribute AlgotradingRequest request,
                         @RequestParam(name = "showArchived", defaultValue = "false") boolean showArchived,
                         Model model) {
        algotradingService.create(principal.id(), request);
        return refreshRows(principal.id(), showArchived, model);
    }

    @PostMapping("/bots/{id}")
    public String update(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @PathVariable long id,
                         @Valid @ModelAttribute AlgotradingRequest request,
                         @RequestParam(name = "showArchived", defaultValue = "false") boolean showArchived,
                         Model model) {
        algotradingService.update(principal.id(), id, request);
        return refreshRows(principal.id(), showArchived, model);
    }

    @PostMapping("/bots/{id}/parameters")
    public String updateParameters(@AuthenticationPrincipal PortalUserPrincipal principal,
                                   @PathVariable long id,
                                   @Valid @ModelAttribute AlgotradingParametersRequest request,
                                   @RequestParam(name = "showArchived", defaultValue = "false") boolean showArchived,
                                   Model model) {
        algotradingService.updateParameters(principal.id(), id, request);
        return refreshRows(principal.id(), showArchived, model);
    }

    @PostMapping("/bots/{id}/start")
    public String start(@AuthenticationPrincipal PortalUserPrincipal principal,
                        @PathVariable long id,
                        @RequestParam(name = "showArchived", defaultValue = "false") boolean showArchived,
                        Model model) {
        algotradingService.start(principal.id(), id);
        return refreshRows(principal.id(), showArchived, model);
    }

    @PostMapping("/bots/{id}/stop")
    public String stop(@AuthenticationPrincipal PortalUserPrincipal principal,
                       @PathVariable long id,
                       @RequestParam(name = "showArchived", defaultValue = "false") boolean showArchived,
                       Model model) {
        algotradingService.stop(principal.id(), id);
        return refreshRows(principal.id(), showArchived, model);
    }

    @PostMapping("/bots/{id}/reload-params")
    public String reload(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @PathVariable long id,
                         @RequestParam(name = "showArchived", defaultValue = "false") boolean showArchived,
                         Model model) {
        algotradingService.reloadParameters(principal.id(), id);
        return refreshRows(principal.id(), showArchived, model);
    }

    @PostMapping("/bots/{id}/archive")
    public String archive(@AuthenticationPrincipal PortalUserPrincipal principal,
                          @PathVariable long id,
                          @RequestParam(name = "showArchived", defaultValue = "false") boolean showArchived,
                          Model model) {
        algotradingService.archive(principal.id(), id);
        return refreshRows(principal.id(), showArchived, model);
    }

    @PostMapping("/bots/{id}/delete")
    public String delete(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @PathVariable long id,
                         @RequestParam(name = "showArchived", defaultValue = "false") boolean showArchived,
                         Model model) {
        algotradingService.delete(principal.id(), id);
        return refreshRows(principal.id(), showArchived, model);
    }

    @GetMapping("/bots/{id}/kelly-risk")
    @ResponseBody
    public BotKellyRiskView kellyRisk(@AuthenticationPrincipal PortalUserPrincipal principal,
                                      @PathVariable long id) {
        return algotradingService.calculateKellyRisk(principal.id(), id);
    }

    private String refreshRows(long userId, boolean showArchived, Model model) {
        populate(userId, showArchived, model);
        return "bots :: botRows";
    }

    private void populate(long userId, boolean showArchived, Model model) {
        List<AlgotradingView> bots = algotradingService.list(userId, showArchived);
        List<BrokerClientView> accounts = brokerClientService.list(userId);
        List<StrategyView> strategies = strategyService.list(userId);
        List<InstrumentPairView> instrumentPairs = instrumentPairService.list();
        List<TimeframeView> timeframes = timeframeService.list();
        List<Long> botIds = bots.stream().map(AlgotradingView::id).toList();
        List<Long> editableBotIds = bots.stream()
                .filter(bot -> bot.status() != AlgotradingStatus.ARCHIVED)
                .map(AlgotradingView::id)
                .toList();
        model.addAttribute("showArchived", showArchived);
        model.addAttribute("archivedStatus", AlgotradingStatus.ARCHIVED);
        model.addAttribute("bots", bots);
        model.addAttribute("orchestratedBotIds", botOrchestratorService.findEnabledBotIds(botIds));
        model.addAttribute("botsWithClosedPositions", algotradingService.findBotIdsWithClosedPositions(editableBotIds));
        model.addAttribute("accounts", accounts);
        model.addAttribute("strategies", strategies);
        model.addAttribute("instrumentPairs", instrumentPairs.stream()
                .filter(pair -> pair.active()).toList());
        model.addAttribute("timeframes", timeframes);
        model.addAttribute("accountLabels", brokerClientMapper.toAccountLabels(accounts));
        model.addAttribute("strategyLabels", strategyMapper.toLabelsById(strategies));
        model.addAttribute("instrumentPairLabels", instrumentPairMapper.toLabelsById(instrumentPairs));
        model.addAttribute("timeframeLabels", timeframeMapper.toLabelsById(timeframes));
        model.addAttribute("directionModes", DirectionMode.values());
        model.addAttribute("sizingModes", SizingMode.values());
        model.addAttribute("leverageOptions", leverageOptions);
    }

}
