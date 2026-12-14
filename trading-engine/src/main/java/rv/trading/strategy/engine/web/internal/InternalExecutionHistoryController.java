package rv.trading.strategy.engine.web.internal;

import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.engine.service.ExecutionHistoryCleanupService;

@Validated
@RestController
public class InternalExecutionHistoryController {

    private final ExecutionHistoryCleanupService cleanupService;

    public InternalExecutionHistoryController(ExecutionHistoryCleanupService cleanupService) {
        this.cleanupService = cleanupService;
    }

    @GetMapping(InternalApiPaths.ALGOTRADING_EXECUTION_SUMMARY)
    public BotExecutionSummaryView executionSummary(
            @PathVariable(InternalApiParams.ID_PATH_PARAM) @Positive long algotradingId) {
        return cleanupService.executionSummary(algotradingId);
    }

    @DeleteMapping(InternalApiPaths.ALGOTRADING_EXECUTION_HISTORY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteExecutionHistory(@PathVariable(InternalApiParams.ID_PATH_PARAM) @Positive long algotradingId) {
        cleanupService.deleteByAlgotradingId(algotradingId);
    }
}
