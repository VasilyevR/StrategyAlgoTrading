package rv.trading.strategy.portal.web.admin;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import rv.trading.strategy.portal.dto.request.IndicatorRequest;
import rv.trading.strategy.portal.service.IndicatorService;

@Controller
@RequestMapping("/admin/indicators")
public class AdminIndicatorController {
    private final IndicatorService indicatorService;

    public AdminIndicatorController(IndicatorService indicatorService) {
        this.indicatorService = indicatorService;
    }

    @PostMapping
    public String create(@Valid @ModelAttribute IndicatorRequest request) {
        indicatorService.create(request);
        return "redirect:/admin";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute IndicatorRequest request) {
        indicatorService.update(id, request);
        return "redirect:/admin";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id) {
        indicatorService.delete(id);
        return "redirect:/admin";
    }
}
