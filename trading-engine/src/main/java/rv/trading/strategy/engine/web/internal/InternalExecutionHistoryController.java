package rv.trading.strategy.engine.web.internal;

import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.contracts.dto.internal.BotKellyRiskView;
import rv.trading.strategy.engine.service.ExecutionHistoryCleanupService;
import rv.trading.strategy.engine.service.KellyRiskService;

import java.util.List;

@Validated
@RestController
public class InternalExecutionHistoryController {

    private final ExecutionHistoryCleanupService cleanupService;

    private final KellyRiskService kellyRiskService;

    public InternalExecutionHistoryController(ExecutionHistoryCleanupService cleanupService,
                                              KellyRiskService kellyRiskService) {
        this.cleanupService = cleanupService;
        this.kellyRiskService = kellyRiskService;
    }

    @GetMapping(InternalApiPaths.ALGOTRADING_EXECUTION_SUMMARY)
    public BotExecutionSummaryView executionSummary(
            @PathVariable(InternalApiParams.ID_PATH_PARAM) @Positive long algotradingId) {
        return cleanupService.executionSummary(algotradingId);
    }

    @GetMapping(InternalApiPaths.ALGOTRADING_KELLY_RISK)
    public BotKellyRiskView kellyRisk(
            @PathVariable(InternalApiParams.ID_PATH_PARAM) @Positive long algotradingId) {
        return kellyRiskService.calculateForBot(algotradingId);
    }

    @GetMapping(InternalApiPaths.ALGOTRADINGS_WITH_CLOSED_POSITIONS)
    public List<Long> botsWithClosedPositions(
            @RequestParam(InternalApiParams.ALGOTRADING_IDS_PARAM) List<Long> algotradingIds) {
        return kellyRiskService.findBotIdsWithClosedPositions(algotradingIds);
    }

    @DeleteMapping(InternalApiPaths.ALGOTRADING_EXECUTION_HISTORY)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteExecutionHistory(@PathVariable(InternalApiParams.ID_PATH_PARAM) @Positive long algotradingId) {
        cleanupService.deleteByAlgotradingId(algotradingId);
    }
}
