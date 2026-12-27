package rv.trading.strategy.collector.controller;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.collector.service.BacktestCandleHistoryService;
import rv.trading.strategy.collector.service.CandleHistoryRangeService;
import rv.trading.strategy.collector.service.CandleStorageService;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Validated
@RestController
@RequiredArgsConstructor
public class InternalCandleController {

    public static final String CANDLES_PATH = "/internal/candles";

    public static final String LIMIT_PARAM = "limit";

    public static final String DEFAULT_LIMIT = "200";

    public static final String DEFAULT_INSTRUMENT_PAIR_ID = "0";

    public static final int MAX_LIMIT = 1000;

    public static final int MAX_HISTORY_RANGE_DAYS = 365;

    private static final Duration MAX_HISTORY_RANGE = Duration.ofDays(MAX_HISTORY_RANGE_DAYS);

    private final CandleStorageService candleStorageService;

    private final BacktestCandleHistoryService backtestCandleHistoryService;

    private final CandleHistoryRangeService candleHistoryRangeService;

    @GetMapping(CANDLES_PATH)
    public List<CandleEvent> getCandles(
            @RequestParam(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM) @Positive long instrumentPairId,
            @RequestParam(InternalApiParams.TIMEFRAME_CODE_PARAM) TimeframeCode timeframeCode,
            @RequestParam(name = LIMIT_PARAM, defaultValue = DEFAULT_LIMIT) @Min(1) @Max(MAX_LIMIT) int limit
    ) {
        return candleStorageService.loadRecentCandles(instrumentPairId, timeframeCode, limit);
    }

    @GetMapping(InternalApiPaths.CANDLES_HISTORY)
    public List<CandleEvent> getHistoricalCandles(
            @RequestParam(InternalApiParams.BROKER_CODE_PARAM) BrokerCode brokerCode,
            @RequestParam(InternalApiParams.SYMBOL_PARAM) @NotBlank String symbol,
            @RequestParam(
                    name = InternalApiParams.MARKET_CATEGORY_PARAM,
                    required = false
            ) String marketCategory,
            @RequestParam(InternalApiParams.TIMEFRAME_CODE_PARAM) TimeframeCode timeframeCode,
            @RequestParam(InternalApiParams.FROM_PARAM) Instant from,
            @RequestParam(InternalApiParams.TO_PARAM) Instant to,
            @RequestParam(
                    name = InternalApiParams.INSTRUMENT_PAIR_ID_PARAM,
                    defaultValue = DEFAULT_INSTRUMENT_PAIR_ID
            ) long instrumentPairId
    ) {
        validateHistoryRange(from, to);
        return backtestCandleHistoryService.fetchHistoricalRange(
                brokerCode,
                instrumentPairId,
                symbol,
                marketCategory,
                timeframeCode,
                from,
                to
        );
    }

    @GetMapping(InternalApiPaths.INTERNAL_CANDLES_RANGE)
    public List<CandleEvent> getCandlesInRange(
            @RequestParam(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM) @Positive long instrumentPairId,
            @RequestParam(InternalApiParams.TIMEFRAME_CODE_PARAM) TimeframeCode timeframeCode,
            @RequestParam(InternalApiParams.FROM_PARAM) Instant from,
            @RequestParam(InternalApiParams.TO_PARAM) Instant to
    ) {
        validateHistoryRange(from, to);
        return candleHistoryRangeService.loadRange(instrumentPairId, timeframeCode, from, to);
    }

    private static void validateHistoryRange(Instant from, Instant to) {
        if (!from.isBefore(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "'from' must be before 'to'");
        }
        if (Duration.between(from, to).compareTo(MAX_HISTORY_RANGE) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Requested range exceeds maximum of " + MAX_HISTORY_RANGE_DAYS + " days"
            );
        }
    }
}
