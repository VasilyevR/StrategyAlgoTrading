package rv.trading.strategy.portal.web;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.portal.dto.request.BrokerClientRequest;
import rv.trading.strategy.portal.dto.request.BrokerClientUpdateRequest;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.BrokerClientService;

@Controller
public class BrokerClientController {
    private final BrokerClientService brokerClientService;

    public BrokerClientController(BrokerClientService brokerClientService) {
        this.brokerClientService = brokerClientService;
    }

    @GetMapping("/accounts")
    public String accounts(@AuthenticationPrincipal PortalUserPrincipal principal, Model model) {
        populate(principal.id(), model);
        return "accounts";
    }

    @PostMapping("/accounts")
    public String create(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @Valid @ModelAttribute BrokerClientRequest request,
                         Model model) {
        brokerClientService.create(principal.id(), request);
        return refreshRows(principal.id(), model);
    }

    @PostMapping("/accounts/{id}")
    public String update(@AuthenticationPrincipal PortalUserPrincipal principal,
                         @PathVariable long id,
                         @Valid @ModelAttribute BrokerClientUpdateRequest request,
                         Model model) {
        brokerClientService.update(principal.id(), id, request);
        return refreshRows(principal.id(), model);
    }

    @PostMapping("/accounts/{id}/delete")
    public String delete(@AuthenticationPrincipal PortalUserPrincipal principal, @PathVariable long id, Model model) {
        brokerClientService.delete(principal.id(), id);
        return refreshRows(principal.id(), model);
    }

    private String refreshRows(long userId, Model model) {
        populate(userId, model);
        return "accounts :: accountRows";
    }

    private void populate(long userId, Model model) {
        model.addAttribute("accounts", brokerClientService.list(userId));
        model.addAttribute("brokerCodes", BrokerCode.values());
    }
}
