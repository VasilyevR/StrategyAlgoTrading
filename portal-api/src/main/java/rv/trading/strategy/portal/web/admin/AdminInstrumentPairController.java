package rv.trading.strategy.portal.web.admin;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import rv.trading.strategy.portal.dto.request.InstrumentPairRequest;
import rv.trading.strategy.portal.service.InstrumentPairService;

@Controller
@RequestMapping("/admin/instrument-pairs")
public class AdminInstrumentPairController {
    private final InstrumentPairService instrumentPairService;

    public AdminInstrumentPairController(InstrumentPairService instrumentPairService) {
        this.instrumentPairService = instrumentPairService;
    }

    @PostMapping
    public String create(@Valid @ModelAttribute InstrumentPairRequest request) {
        instrumentPairService.create(request);
        return "redirect:/admin";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute InstrumentPairRequest request) {
        instrumentPairService.update(id, request);
        return "redirect:/admin";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id) {
        instrumentPairService.delete(id);
        return "redirect:/admin";
    }

    @PostMapping("/{id}/refresh")
    public String refresh(@PathVariable long id) {
        instrumentPairService.refreshFromExchange(id);
        return "redirect:/admin";
    }
}
