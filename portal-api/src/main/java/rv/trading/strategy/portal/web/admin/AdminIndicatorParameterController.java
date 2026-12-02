package rv.trading.strategy.portal.web.admin;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import rv.trading.strategy.portal.dto.request.IndicatorParameterRequest;
import rv.trading.strategy.portal.service.IndicatorParameterService;

@Controller
@RequestMapping("/admin/indicator-parameters")
public class AdminIndicatorParameterController {
    private final IndicatorParameterService indicatorParameterService;

    public AdminIndicatorParameterController(IndicatorParameterService indicatorParameterService) {
        this.indicatorParameterService = indicatorParameterService;
    }

    @PostMapping
    public String create(@Valid @ModelAttribute IndicatorParameterRequest request) {
        indicatorParameterService.create(request);
        return "redirect:/admin";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute IndicatorParameterRequest request) {
        indicatorParameterService.update(id, request);
        return "redirect:/admin";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id) {
        indicatorParameterService.delete(id);
        return "redirect:/admin";
    }
}
