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
import rv.trading.strategy.portal.service.IndicatorParameterService;
import rv.trading.strategy.portal.dto.request.IndicatorParameterRequest;
import rv.trading.strategy.portal.dto.view.IndicatorParameterView;

import java.util.List;

@Validated
@RestController
@RequestMapping(PortalApiPaths.REFERENCE)
public class IndicatorParameterController {
    private final IndicatorParameterService service;

    public IndicatorParameterController(IndicatorParameterService service) {
        this.service = service;
    }

    @GetMapping(PortalApiPaths.INDICATOR_PARAMETERS_SUFFIX)
    public List<IndicatorParameterView> list() {
        return service.list();
    }

    @GetMapping(PortalApiPaths.INDICATOR_PARAMETERS_SUFFIX + PortalApiPaths.ID_PATH)
    public IndicatorParameterView get(@PathVariable(PortalApiPaths.ID_PATH_PARAM) @Positive long id) {
        return service.get(id);
    }

    @PostMapping(PortalApiPaths.INDICATOR_PARAMETERS_SUFFIX)
    public IndicatorParameterView create(@Valid @RequestBody IndicatorParameterRequest request) {
        return service.create(request);
    }

    @PutMapping(PortalApiPaths.INDICATOR_PARAMETERS_SUFFIX + PortalApiPaths.ID_PATH)
    public IndicatorParameterView update(@PathVariable(PortalApiPaths.ID_PATH_PARAM) @Positive long id,
                                         @Valid @RequestBody IndicatorParameterRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping(PortalApiPaths.INDICATOR_PARAMETERS_SUFFIX + PortalApiPaths.ID_PATH)
    public void delete(@PathVariable(PortalApiPaths.ID_PATH_PARAM) @Positive long id) {
        service.delete(id);
    }

    @GetMapping(PortalApiPaths.INDICATOR_ID_PARAMETERS_SUFFIX)
    public List<IndicatorParameterView> listForIndicator(
            @PathVariable(PortalApiPaths.INDICATOR_ID_PATH_PARAM) @Positive long indicatorId) {
        return service.listForIndicator(indicatorId);
    }
}
