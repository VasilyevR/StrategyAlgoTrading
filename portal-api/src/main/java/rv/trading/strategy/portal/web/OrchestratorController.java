package rv.trading.strategy.portal.web;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.indicator.IndicatorMetricCatalog;
import rv.trading.strategy.portal.dto.request.BotOrchestratorRuleRequest;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.dto.view.IndicatorParameterView;
import rv.trading.strategy.portal.dto.view.IndicatorView;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.service.BotOrchestratorService;
import rv.trading.strategy.portal.service.IndicatorParameterService;
import rv.trading.strategy.portal.service.IndicatorService;
import rv.trading.strategy.portal.service.TimeframeService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
public class OrchestratorController {

    private final BotOrchestratorService orchestratorService;

    private final AlgotradingService algotradingService;

    private final TimeframeService timeframeService;

    private final IndicatorService indicatorService;

    private final IndicatorParameterService indicatorParameterService;

    public OrchestratorController(BotOrchestratorService orchestratorService,
                                  AlgotradingService algotradingService,
                                  TimeframeService timeframeService,
                                  IndicatorService indicatorService,
                                  IndicatorParameterService indicatorParameterService) {
        this.orchestratorService = orchestratorService;
        this.algotradingService = algotradingService;
        this.timeframeService = timeframeService;
        this.indicatorService = indicatorService;
        this.indicatorParameterService = indicatorParameterService;
    }

    @GetMapping("/orchestrator")
    public String orchestrator(@AuthenticationPrincipal PortalUserPrincipal principal, Model model) {
        populate(principal.id(), model);
        return "orchestrator";
    }

    @PostMapping("/orchestrator")
    public String create(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @Valid @ModelAttribute BotOrchestratorRuleRequest request,
                         Model model) {
        orchestratorService.create(principal.id(), request);
        populateRuleBuilderModel(model);
        model.addAttribute("rules", orchestratorService.listRules(principal.id()));
        return "orchestrator :: ruleCards";
    }

    @PostMapping("/orchestrator/{id}")
    public String update(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @PathVariable long id,
                         @Valid @ModelAttribute BotOrchestratorRuleRequest request,
                         Model model) {
        orchestratorService.update(principal.id(), id, request);
        populateRuleBuilderModel(model);
        model.addAttribute("rules", orchestratorService.listRules(principal.id()));
        return "orchestrator :: ruleCards";
    }

    @PostMapping("/orchestrator/{id}/toggle")
    public String toggle(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @PathVariable long id,
                         Model model) {
        orchestratorService.toggleEnabled(principal.id(), id);
        populateRuleBuilderModel(model);
        model.addAttribute("rules", orchestratorService.listRules(principal.id()));
        return "orchestrator :: ruleCards";
    }

    @PostMapping("/orchestrator/{id}/delete")
    public String delete(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @PathVariable long id,
                         Model model) {
        orchestratorService.delete(principal.id(), id);
        populateRuleBuilderModel(model);
        model.addAttribute("rules", orchestratorService.listRules(principal.id()));
        return "orchestrator :: ruleCards";
    }

    private void populate(long userId, Model model) {
        List<AlgotradingView> bots = algotradingService.list(userId, false);
        model.addAttribute("bots", bots);
        populateRuleBuilderModel(model);
        model.addAttribute("rules", orchestratorService.listRules(userId));
    }

    private void populateRuleBuilderModel(Model model) {
        List<IndicatorView> indicators = indicatorService.list();
        Map<Long, List<String>> metricsByIndicatorId = new LinkedHashMap<>();
        Map<Long, List<IndicatorParameterView>> paramsByIndicatorId = new LinkedHashMap<>();
        for (IndicatorView indicator : indicators) {
            metricsByIndicatorId.put(indicator.id(), IndicatorMetricCatalog.metricsFor(indicator.code()));
            paramsByIndicatorId.put(indicator.id(), indicatorParameterService.listForIndicator(indicator.id()));
        }

        model.addAttribute("timeframes", timeframeService.list());
        model.addAttribute("indicators", indicators);
        model.addAttribute("metricsByIndicatorId", metricsByIndicatorId);
        model.addAttribute("paramsByIndicatorId", paramsByIndicatorId);
        model.addAttribute("operators", ComparisonOperator.values());
        model.addAttribute("operandTypes", OrchestratorRightOperandType.values());
    }
}
