package rv.trading.strategy.portal.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.StrategyService;
import rv.trading.strategy.portal.dto.request.StrategyRequest;
import rv.trading.strategy.portal.dto.view.StrategyView;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/strategies")
public class StrategyController {
    private final StrategyService strategyService;

    public StrategyController(StrategyService strategyService) {
        this.strategyService = strategyService;
    }

    @GetMapping
    public List<StrategyView> list(@AuthenticationPrincipal PortalUserPrincipal principal) {
        return strategyService.list(principal.id());
    }

    @PostMapping
    public StrategyView create(@AuthenticationPrincipal PortalUserPrincipal principal,
                               @Valid @RequestBody StrategyRequest request) {
        return strategyService.create(principal.id(), request);
    }

    @PutMapping("/{id}")
    public StrategyView update(@AuthenticationPrincipal PortalUserPrincipal principal,
                               @PathVariable @Positive long id, @Valid @RequestBody StrategyRequest request) {
        return strategyService.update(principal.id(), id, request);
    }

    @DeleteMapping("/{id}")
    public void delete(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable @Positive long id) {
        strategyService.delete(principal.id(), id);
    }

    @PostMapping("/{id}/clone")
    public StrategyView clone(@AuthenticationPrincipal PortalUserPrincipal principal,
                              @PathVariable @Positive long id, @RequestParam @NotBlank String name) {
        return strategyService.clone(principal.id(), id, name);
    }

    @PostMapping("/{id}/shares/{userId}")
    public void share(@AuthenticationPrincipal PortalUserPrincipal principal,
                      @PathVariable @Positive long id, @PathVariable @Positive long userId,
                      @RequestParam boolean allowCopy) {
        strategyService.share(principal.id(), id, userId, allowCopy);
    }

    @DeleteMapping("/{id}/shares/{userId}")
    public void unshare(@AuthenticationPrincipal PortalUserPrincipal principal,
                        @PathVariable @Positive long id, @PathVariable @Positive long userId) {
        strategyService.unshare(principal.id(), id, userId);
    }
}
