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
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.indicator.IndicatorMetricCatalog;
import rv.trading.strategy.portal.dto.request.BotOrchestratorAttachTemplateRequest;
import rv.trading.strategy.portal.dto.request.BotOrchestratorRuleRequest;
import rv.trading.strategy.portal.dto.request.BotOrchestratorTemplateRequest;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.dto.view.IndicatorParameterView;
import rv.trading.strategy.portal.dto.view.IndicatorView;
import rv.trading.strategy.portal.dto.view.InstrumentPairView;
import rv.trading.strategy.portal.dto.view.TimeframeView;
import rv.trading.strategy.portal.mapper.BotOrchestratorMapper;
import rv.trading.strategy.portal.mapper.InstrumentPairMapper;
import rv.trading.strategy.portal.mapper.TimeframeMapper;
import rv.trading.strategy.portal.security.PortalSecurityAuthorities;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.service.BotOrchestratorService;
import rv.trading.strategy.portal.service.BotOrchestratorTemplateService;
import rv.trading.strategy.portal.service.IndicatorParameterService;
import rv.trading.strategy.portal.service.IndicatorService;
import rv.trading.strategy.portal.service.InstrumentPairService;
import rv.trading.strategy.portal.service.TimeframeService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
public class OrchestratorController {

    private final BotOrchestratorService orchestratorService;

    private final BotOrchestratorTemplateService templateService;

    private final AlgotradingService algotradingService;

    private final TimeframeService timeframeService;

    private final InstrumentPairService instrumentPairService;

    private final IndicatorService indicatorService;

    private final IndicatorParameterService indicatorParameterService;

    private final BotOrchestratorMapper botOrchestratorMapper;

    private final InstrumentPairMapper instrumentPairMapper;

    private final TimeframeMapper timeframeMapper;

    public OrchestratorController(BotOrchestratorService orchestratorService,
                                  BotOrchestratorTemplateService templateService,
                                  AlgotradingService algotradingService,
                                  TimeframeService timeframeService,
                                  InstrumentPairService instrumentPairService,
                                  IndicatorService indicatorService,
                                  IndicatorParameterService indicatorParameterService,
                                  BotOrchestratorMapper botOrchestratorMapper,
                                  InstrumentPairMapper instrumentPairMapper,
                                  TimeframeMapper timeframeMapper) {
        this.orchestratorService = orchestratorService;
        this.templateService = templateService;
        this.algotradingService = algotradingService;
        this.timeframeService = timeframeService;
        this.instrumentPairService = instrumentPairService;
        this.indicatorService = indicatorService;
        this.indicatorParameterService = indicatorParameterService;
        this.botOrchestratorMapper = botOrchestratorMapper;
        this.instrumentPairMapper = instrumentPairMapper;
        this.timeframeMapper = timeframeMapper;
    }

    @GetMapping("/orchestrator")
    public String orchestrator(@AuthenticationPrincipal PortalUserPrincipal principal, Model model) {
        populate(principal, model);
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

    @PostMapping("/orchestrator/from-template")
    public String createFromTemplate(@AuthenticationPrincipal PortalUserPrincipal principal,
                                     @Valid @ModelAttribute BotOrchestratorAttachTemplateRequest request,
                                     Model model) {
        orchestratorService.createFromTemplate(principal.id(), request);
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

    @PostMapping("/orchestrator/templates")
    public String createTemplate(@AuthenticationPrincipal PortalUserPrincipal principal,
                                 @Valid @ModelAttribute BotOrchestratorTemplateRequest request,
                                 Model model) {
        boolean isAdmin = isAdmin(principal);
        templateService.create(principal.id(), isAdmin, request);
        populateRuleBuilderModel(model);
        model.addAttribute("templates", templateService.listTemplates(principal.id(), isAdmin));
        return "orchestrator :: templateSectionWithOob";
    }

    @PostMapping("/orchestrator/templates/{id}")
    public String updateTemplate(@AuthenticationPrincipal PortalUserPrincipal principal,
                                 @PathVariable long id,
                                 @Valid @ModelAttribute BotOrchestratorTemplateRequest request,
                                 Model model) {
        boolean isAdmin = isAdmin(principal);
        templateService.update(principal.id(), isAdmin, id, request);
        populateRuleBuilderModel(model);
        model.addAttribute("templates", templateService.listTemplates(principal.id(), isAdmin));
        return "orchestrator :: templateSectionWithOob";
    }

    @PostMapping("/orchestrator/templates/{id}/delete")
    public String deleteTemplate(@AuthenticationPrincipal PortalUserPrincipal principal,
                                 @PathVariable long id,
                                 Model model) {
        boolean isAdmin = isAdmin(principal);
        templateService.delete(principal.id(), isAdmin, id);
        populateRuleBuilderModel(model);
        model.addAttribute("templates", templateService.listTemplates(principal.id(), isAdmin));
        return "orchestrator :: templateSectionWithOob";
    }

    private void populate(PortalUserPrincipal principal, Model model) {
        long userId = principal.id();
        boolean isAdmin = isAdmin(principal);
        List<AlgotradingView> bots = algotradingService.list(userId, false);
        model.addAttribute("bots", bots);
        List<TimeframeView> timeframes = timeframeService.list();
        populateRuleBuilderModel(model, timeframes);
        List<InstrumentPairView> instrumentPairs = instrumentPairService.list();
        model.addAttribute("botLabels", botOrchestratorMapper.toBotLabels(
                bots,
                instrumentPairMapper.toLabelsById(instrumentPairs),
                timeframeMapper.toLabelsById(timeframes)));
        model.addAttribute("rules", orchestratorService.listRules(userId));
        model.addAttribute("templates", templateService.listTemplates(userId, isAdmin));
    }

    private void populateRuleBuilderModel(Model model) {
        populateRuleBuilderModel(model, timeframeService.list());
    }

    private void populateRuleBuilderModel(Model model, List<TimeframeView> timeframes) {
        List<IndicatorView> indicators = indicatorService.list();
        Map<Long, List<String>> metricsByIndicatorId = new LinkedHashMap<>();
        Map<Long, List<IndicatorParameterView>> paramsByIndicatorId = new LinkedHashMap<>();
        for (IndicatorView indicator : indicators) {
            metricsByIndicatorId.put(indicator.id(), IndicatorMetricCatalog.metricsFor(indicator.code()));
            paramsByIndicatorId.put(indicator.id(), indicatorParameterService.listForIndicator(indicator.id()));
        }

        model.addAttribute("timeframes", timeframes);
        model.addAttribute("indicators", indicators);
        model.addAttribute("metricsByIndicatorId", metricsByIndicatorId);
        model.addAttribute("paramsByIndicatorId", paramsByIndicatorId);
        model.addAttribute("operators", ComparisonOperator.values());
        model.addAttribute("operandTypes", OrchestratorRightOperandType.values());
        model.addAttribute("modes", OrchestratorMode.values());
        model.addAttribute("actionTypes", OrchestratorActionType.values());
    }

    private boolean isAdmin(PortalUserPrincipal principal) {
        return principal != null && principal.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals(PortalSecurityAuthorities.ROLE_ADMIN));
    }
}
