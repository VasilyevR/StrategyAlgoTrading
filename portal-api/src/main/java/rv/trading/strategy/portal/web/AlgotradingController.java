package rv.trading.strategy.portal.web;

import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RestController;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.dto.request.AlgotradingRequest;
import rv.trading.strategy.portal.dto.view.AlgotradingView;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/algotradings")
public class AlgotradingController {
    private final AlgotradingService algotradingService;

    public AlgotradingController(AlgotradingService algotradingService) {
        this.algotradingService = algotradingService;
    }

    @GetMapping
    public List<AlgotradingView> list(@AuthenticationPrincipal PortalUserPrincipal principal) {
        return algotradingService.list(principal.id());
    }

    @PostMapping
    public AlgotradingView create(@AuthenticationPrincipal PortalUserPrincipal principal,
                                  @Valid @RequestBody AlgotradingRequest request) {
        return algotradingService.create(principal.id(), request);
    }

    @PutMapping("/{id}")
    public AlgotradingView update(@AuthenticationPrincipal PortalUserPrincipal principal,
                                  @PathVariable @Positive long id,
                                  @Valid @RequestBody AlgotradingRequest request) {
        return algotradingService.update(principal.id(), id, request);
    }

    @DeleteMapping("/{id}")
    public void delete(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable @Positive long id) {
        algotradingService.delete(principal.id(), id);
    }

    @PostMapping("/{id}/start")
    public void start(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable @Positive long id) {
        algotradingService.start(principal.id(), id);
    }

    @PostMapping("/{id}/stop")
    public void stop(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable @Positive long id) {
        algotradingService.stop(principal.id(), id);
    }

    @PostMapping("/{id}/reload-params")
    public void reload(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable @Positive long id) {
        algotradingService.reloadParameters(principal.id(), id);
    }
}
