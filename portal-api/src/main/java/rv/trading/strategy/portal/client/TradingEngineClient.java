package rv.trading.strategy.portal.client;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.DeleteExchange;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.BacktestJobView;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.contracts.dto.internal.BotKellyRiskView;
import rv.trading.strategy.contracts.dto.internal.OrderView;
import rv.trading.strategy.contracts.dto.internal.PageResponse;
import rv.trading.strategy.contracts.dto.internal.PositionView;
import rv.trading.strategy.contracts.dto.internal.SignalView;
import rv.trading.strategy.contracts.enums.PositionStatus;

import java.util.List;

@HttpExchange
public interface TradingEngineClient {

    @GetExchange(InternalApiPaths.ALGOTRADING_EXECUTION_SUMMARY)
    BotExecutionSummaryView executionSummary(@PathVariable(InternalApiParams.ID_PATH_PARAM) long algotradingId);

    @GetExchange(InternalApiPaths.ALGOTRADING_KELLY_RISK)
    BotKellyRiskView kellyRisk(@PathVariable(InternalApiParams.ID_PATH_PARAM) long algotradingId);

    @GetExchange(InternalApiPaths.ALGOTRADINGS_WITH_CLOSED_POSITIONS)
    List<Long> botsWithClosedPositions(@RequestParam(InternalApiParams.ALGOTRADING_IDS_PARAM) List<Long> algotradingIds);

    @DeleteExchange(InternalApiPaths.ALGOTRADING_EXECUTION_HISTORY)
    void deleteExecutionHistory(@PathVariable(InternalApiParams.ID_PATH_PARAM) long algotradingId);

    @GetExchange(InternalApiPaths.POSITIONS)
    List<PositionView> positions(@RequestParam(InternalApiParams.BROKER_CLIENT_IDS_PARAM) List<Long> brokerClientIds,
                                 @RequestParam(value = InternalApiParams.STATUS_PARAM, required = false)
                                 PositionStatus status);

    @GetExchange(InternalApiPaths.ORDERS)
    PageResponse<OrderView> orders(@RequestParam(InternalApiParams.BROKER_CLIENT_IDS_PARAM)
                                   List<Long> brokerClientIds,
                                    @RequestParam(InternalApiParams.PAGE_PARAM) int page,
                                    @RequestParam(InternalApiParams.SIZE_PARAM) int size);

    @GetExchange(InternalApiPaths.SIGNALS)
    PageResponse<SignalView> signals(@RequestParam(InternalApiParams.ALGOTRADING_ID_PARAM) long algotradingId,
                                     @RequestParam(InternalApiParams.PAGE_PARAM) int page,
                                     @RequestParam(InternalApiParams.SIZE_PARAM) int size);

    @PostExchange(InternalApiPaths.BACKTEST)
    BacktestReport runBacktest(@RequestBody BacktestRequest request);

    @PostExchange(InternalApiPaths.BACKTEST_JOBS)
    BacktestJobView submitBacktest(@RequestBody BacktestRequest request);

    @GetExchange(InternalApiPaths.BACKTEST_JOB_BY_ID)
    BacktestJobView getBacktestJob(@PathVariable(InternalApiParams.JOB_ID_PATH_PARAM) String jobId);
}
