package rv.trading.strategy.portal.web.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.WorkerStatusUpdateRequest;
import rv.trading.strategy.contracts.dto.internal.WorkerTimeframeUpdateRequest;
import rv.trading.strategy.portal.service.AlgotradingService;

import java.util.List;

@Validated
@RestController
public class InternalAlgotradingController {
    private final AlgotradingService algotradingService;

    public InternalAlgotradingController(AlgotradingService algotradingService) {
        this.algotradingService = algotradingService;
    }

    @GetMapping(InternalApiPaths.ACTIVE_ALGOTRADINGS)
    public List<AlgotradingRuntimeConfig> active() {
        return algotradingService.activeRuntimeConfigs();
    }

    @GetMapping(InternalApiPaths.ALGOTRADING_BY_ID)
    public AlgotradingRuntimeConfig get(@PathVariable(InternalApiParams.ID_PATH_PARAM) @Positive long id) {
        return algotradingService.runtimeConfig(id);
    }

    @PostMapping(InternalApiPaths.ALGOTRADING_STATUS)
    public ResponseEntity<Void> updateStatus(@PathVariable(InternalApiParams.ID_PATH_PARAM) @Positive long id,
                                             @Valid @RequestBody WorkerStatusUpdateRequest request) {
        algotradingService.updateWorkerStatus(id, request.status(), request.errorMessage());
        return ResponseEntity.noContent().build();
    }

    @PostMapping(InternalApiPaths.ALGOTRADING_TIMEFRAME)
    public ResponseEntity<Void> updateTimeframe(@PathVariable(InternalApiParams.ID_PATH_PARAM) @Positive long id,
                                                @Valid @RequestBody WorkerTimeframeUpdateRequest request) {
        algotradingService.updateActiveTimeframeFromEngine(id, request.timeframeCode());
        return ResponseEntity.noContent().build();
    }
}
