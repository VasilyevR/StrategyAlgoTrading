package rv.trading.strategy.portal.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.portal.mapper.PortalViewMapper;
import rv.trading.strategy.portal.dto.view.IndicatorParameterView;
import rv.trading.strategy.portal.dto.view.IndicatorView;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.IndicatorParameterService;
import rv.trading.strategy.portal.service.IndicatorService;
import rv.trading.strategy.portal.service.StrategyService;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
public class StrategyController {
    private final StrategyService strategyService;

    private final IndicatorService indicatorService;

    private final IndicatorParameterService parameterService;

    private final PortalViewMapper mapper;

    public StrategyController(StrategyService strategyService, IndicatorService indicatorService,
                              IndicatorParameterService parameterService, PortalViewMapper mapper) {
        this.strategyService = strategyService;
        this.indicatorService = indicatorService;
        this.parameterService = parameterService;
        this.mapper = mapper;
    }

    @GetMapping("/strategies")
    public String strategies(@AuthenticationPrincipal PortalUserPrincipal principal, Model model) {
        populate(principal.id(), model);
        return "strategies";
    }

    @GetMapping("/strategies/indicator-parameters")
    public String indicatorParameters(@RequestParam long indicatorId, @RequestParam int row, Model model) {
        model.addAttribute("parameters", parameterService.listForIndicator(indicatorId));
        model.addAttribute("row", row);
        return "strategies :: indicatorParameters";
    }

    @PostMapping("/strategies")
    public String create(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @RequestParam String name,
                         @RequestParam(required = false) String description,
                         @RequestParam ExitMode exitMode,
                         @RequestParam(name = "indicatorId", required = false) List<Long> indicatorIds,
                         @RequestParam(name = "alias", required = false) List<String> aliases,
                         @RequestParam(name = "role", required = false) List<IndicatorRole> roles,
                         @RequestParam(name = "conditionGroup", required = false) List<Integer> conditionGroups,
                         @RequestParam MultiValueMap<String, String> form) {
        strategyService.create(principal.id(), mapper.toStrategyRequest(name, description, exitMode,
                indicatorIds, aliases, roles, conditionGroups, form));
        return "redirect:/strategies";
    }

    @PostMapping("/strategies/{id}")
    public String update(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @PathVariable long id,
                         @RequestParam String name,
                         @RequestParam(required = false) String description,
                         @RequestParam ExitMode exitMode,
                         @RequestParam(name = "indicatorId", required = false) List<Long> indicatorIds,
                         @RequestParam(name = "alias", required = false) List<String> aliases,
                         @RequestParam(name = "role", required = false) List<IndicatorRole> roles,
                         @RequestParam(name = "conditionGroup", required = false) List<Integer> conditionGroups,
                         @RequestParam MultiValueMap<String, String> form) {
        strategyService.update(principal.id(), id, mapper.toStrategyRequest(name, description, exitMode,
                indicatorIds, aliases, roles, conditionGroups, form));
        return "redirect:/strategies";
    }

    @PostMapping("/strategies/{id}/copy")
    public String copy(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable long id,
                       @RequestParam String name) {
        strategyService.clone(principal.id(), id, name);
        return "redirect:/strategies";
    }

    @PostMapping("/strategies/{id}/delete")
    public String delete(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable long id) {
        strategyService.delete(principal.id(), id);
        return "redirect:/strategies";
    }

    @PostMapping("/strategies/{id}/shares")
    public String share(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable long id,
                        @RequestParam long recipientId, @RequestParam(defaultValue = "false") boolean allowCopy) {
        strategyService.share(principal.id(), id, recipientId, allowCopy);
        return "redirect:/strategies";
    }

    @PostMapping("/strategies/{id}/shares/{recipientId}/delete")
    public String unshare(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable long id,
                          @PathVariable long recipientId) {
        strategyService.unshare(principal.id(), id, recipientId);
        return "redirect:/strategies";
    }

    private void populate(long userId, Model model) {
        List<IndicatorView> indicators = indicatorService.list();
        List<IndicatorParameterView> initialParameters = indicators.isEmpty()
                ? List.of()
                : parameterService.listForIndicator(indicators.getFirst().id());
        List<IndicatorParameterView> parameterDefaults = parameterService.list();
        Map<Long, List<IndicatorParameterView>> parametersByIndicatorId = parameterDefaults.stream()
                .collect(Collectors.groupingBy(IndicatorParameterView::indicatorId));
        model.addAttribute("strategies", strategyService.list(userId));
        model.addAttribute("indicators", indicators);
        model.addAttribute("exitModes", ExitMode.values());
        model.addAttribute("indicatorRoles", IndicatorRole.values());
        model.addAttribute("parameterDefaults", parameterDefaults);
        model.addAttribute("initialParameters", initialParameters);
        model.addAttribute("parametersByIndicatorId", parametersByIndicatorId);
    }

}
