package rv.trading.strategy.portal.web.admin;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import rv.trading.strategy.portal.dto.request.BrokerRequest;
import rv.trading.strategy.portal.service.BrokerService;

@Controller
@RequestMapping("/admin/brokers")
public class AdminBrokerController {
    private final BrokerService brokerService;

    public AdminBrokerController(BrokerService brokerService) {
        this.brokerService = brokerService;
    }

    @PostMapping
    public String create(@Valid @ModelAttribute BrokerRequest request) {
        brokerService.create(request);
        return "redirect:/admin";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute BrokerRequest request) {
        brokerService.update(id, request);
        return "redirect:/admin";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id) {
        brokerService.delete(id);
        return "redirect:/admin";
    }
}
