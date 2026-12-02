package rv.trading.strategy.portal.web.admin;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import rv.trading.strategy.portal.dto.request.InstrumentRequest;
import rv.trading.strategy.portal.service.InstrumentService;

@Controller
@RequestMapping("/admin/instruments")
public class AdminInstrumentController {
    private final InstrumentService instrumentService;

    public AdminInstrumentController(InstrumentService instrumentService) {
        this.instrumentService = instrumentService;
    }

    @PostMapping
    public String create(@Valid @ModelAttribute InstrumentRequest request) {
        instrumentService.create(request);
        return "redirect:/admin";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute InstrumentRequest request) {
        instrumentService.update(id, request);
        return "redirect:/admin";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id) {
        instrumentService.delete(id);
        return "redirect:/admin";
    }
}
