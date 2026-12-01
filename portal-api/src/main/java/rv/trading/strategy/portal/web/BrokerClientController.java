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
import rv.trading.strategy.portal.service.BrokerClientService;
import rv.trading.strategy.portal.dto.request.BrokerClientRequest;
import rv.trading.strategy.portal.dto.view.BrokerClientView;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/broker-clients")
public class BrokerClientController {
    private final BrokerClientService brokerClientService;

    public BrokerClientController(BrokerClientService brokerClientService) {
        this.brokerClientService = brokerClientService;
    }

    @GetMapping
    public List<BrokerClientView> list(@AuthenticationPrincipal PortalUserPrincipal principal) {
        return brokerClientService.list(principal.id());
    }

    @PostMapping
    public BrokerClientView create(@AuthenticationPrincipal PortalUserPrincipal principal,
                                   @Valid @RequestBody BrokerClientRequest request) {
        return brokerClientService.create(principal.id(), request);
    }

    @PutMapping("/{id}")
    public BrokerClientView update(@AuthenticationPrincipal PortalUserPrincipal principal,
                                   @PathVariable @Positive long id,
                                   @Valid @RequestBody BrokerClientRequest request) {
        return brokerClientService.update(principal.id(), id, request);
    }

    @DeleteMapping("/{id}")
    public void delete(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable @Positive long id) {
        brokerClientService.delete(principal.id(), id);
    }
}
