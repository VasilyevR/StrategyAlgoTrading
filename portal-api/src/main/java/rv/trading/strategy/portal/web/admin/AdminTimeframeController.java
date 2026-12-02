package rv.trading.strategy.portal.web.admin;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import rv.trading.strategy.portal.dto.request.TimeframeRequest;
import rv.trading.strategy.portal.service.TimeframeService;

@Controller
@RequestMapping("/admin/timeframes")
public class AdminTimeframeController {
    private final TimeframeService timeframeService;

    public AdminTimeframeController(TimeframeService timeframeService) {
        this.timeframeService = timeframeService;
    }

    @PostMapping
    public String create(@Valid @ModelAttribute TimeframeRequest request) {
        timeframeService.create(request);
        return "redirect:/admin";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute TimeframeRequest request) {
        timeframeService.update(id, request);
        return "redirect:/admin";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id) {
        timeframeService.delete(id);
        return "redirect:/admin";
    }
}
