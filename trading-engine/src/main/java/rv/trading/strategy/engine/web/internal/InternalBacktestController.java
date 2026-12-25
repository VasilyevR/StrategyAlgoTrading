package rv.trading.strategy.engine.web.internal;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.BacktestJobView;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.engine.service.BacktestService;

@Validated
@RestController
@RequiredArgsConstructor
public class InternalBacktestController {

    private final BacktestService backtestService;

    @PostMapping(InternalApiPaths.BACKTEST)
    public BacktestReport runBacktest(@Valid @RequestBody BacktestRequest request) {
        return backtestService.runBacktest(request);
    }

    @PostMapping(InternalApiPaths.BACKTEST_JOBS)
    public BacktestJobView submitBacktest(@Valid @RequestBody BacktestRequest request) {
        return backtestService.submitBacktest(request);
    }

    @GetMapping(InternalApiPaths.BACKTEST_JOB_BY_ID)
    public BacktestJobView getBacktestJob(@PathVariable(InternalApiParams.JOB_ID_PATH_PARAM) String jobId) {
        return backtestService.getBacktestJob(jobId);
    }
}
