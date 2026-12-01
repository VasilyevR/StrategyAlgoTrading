package rv.trading.strategy.portal.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rv.trading.strategy.portal.service.InstrumentPairService;
import rv.trading.strategy.portal.dto.request.InstrumentPairRequest;
import rv.trading.strategy.portal.dto.view.InstrumentPairView;

import java.util.List;

@Validated
@RestController
@RequestMapping(PortalApiPaths.INSTRUMENT_PAIRS)
public class InstrumentPairController {
    private final InstrumentPairService service;

    public InstrumentPairController(InstrumentPairService service) {
        this.service = service;
    }

    @GetMapping
    public List<InstrumentPairView> list() {
        return service.list();
    }

    @GetMapping(PortalApiPaths.ID_PATH)
    public InstrumentPairView get(@PathVariable(PortalApiPaths.ID_PATH_PARAM) @Positive long id) {
        return service.get(id);
    }

    @PostMapping
    public InstrumentPairView create(@Valid @RequestBody InstrumentPairRequest request) {
        return service.create(request);
    }

    @PutMapping(PortalApiPaths.ID_PATH)
    public InstrumentPairView update(@PathVariable(PortalApiPaths.ID_PATH_PARAM) @Positive long id, @Valid @RequestBody InstrumentPairRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping(PortalApiPaths.ID_PATH)
    public void delete(@PathVariable(PortalApiPaths.ID_PATH_PARAM) @Positive long id) {
        service.delete(id);
    }
}
