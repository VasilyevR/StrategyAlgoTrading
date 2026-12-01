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
import rv.trading.strategy.portal.service.TimeframeService;
import rv.trading.strategy.portal.dto.request.TimeframeRequest;
import rv.trading.strategy.portal.dto.view.TimeframeView;

import java.util.List;

@Validated
@RestController
@RequestMapping(PortalApiPaths.TIMEFRAMES)
public class TimeframeController {
    private final TimeframeService service;

    public TimeframeController(TimeframeService service) {
        this.service = service;
    }

    @GetMapping
    public List<TimeframeView> list() {
        return service.list();
    }

    @GetMapping(PortalApiPaths.ID_PATH)
    public TimeframeView get(@PathVariable(PortalApiPaths.ID_PATH_PARAM) @Positive long id) {
        return service.get(id);
    }

    @PostMapping
    public TimeframeView create(@Valid @RequestBody TimeframeRequest request) {
        return service.create(request);
    }

    @PutMapping(PortalApiPaths.ID_PATH)
    public TimeframeView update(@PathVariable(PortalApiPaths.ID_PATH_PARAM) @Positive long id, @Valid @RequestBody TimeframeRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping(PortalApiPaths.ID_PATH)
    public void delete(@PathVariable(PortalApiPaths.ID_PATH_PARAM) @Positive long id) {
        service.delete(id);
    }
}
