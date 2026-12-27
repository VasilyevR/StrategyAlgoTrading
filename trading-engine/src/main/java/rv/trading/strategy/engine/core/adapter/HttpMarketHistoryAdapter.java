package rv.trading.strategy.engine.core.adapter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.engine.core.port.history.MarketHistoryPort;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

@Component
public class HttpMarketHistoryAdapter implements MarketHistoryPort {
    public static final String CANDLES_PATH = "/internal/candles";
    public static final String INSTRUMENT_PAIR_ID_PARAM = "instrumentPairId";
    public static final String TIMEFRAME_CODE_PARAM = "timeframeCode";
    public static final String LIMIT_PARAM = "limit";

    private final RestClient restClient;
    private final TransientHttpRetry retry;

    @Autowired
    public HttpMarketHistoryAdapter(@Qualifier("marketCollectorRestClient") RestClient restClient) {
        this(restClient, TransientHttpRetry.DEFAULT_BACKOFF_MILLIS);
    }

    HttpMarketHistoryAdapter(RestClient restClient, long retryBackoffMillis) {
        this.restClient = restClient;
        this.retry = new TransientHttpRetry(TransientHttpRetry.DEFAULT_MAX_ATTEMPTS, retryBackoffMillis);
    }

    @Override
    public List<CandleEvent> loadRecentCandles(long instrumentPairId, TimeframeCode timeframeCode, int limit) {
        CandleEvent[] candles = retry.execute(() -> restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path(CANDLES_PATH)
                        .queryParam(INSTRUMENT_PAIR_ID_PARAM, instrumentPairId)
                        .queryParam(TIMEFRAME_CODE_PARAM, timeframeCode)
                        .queryParam(LIMIT_PARAM, Math.max(1, limit))
                        .build())
                .retrieve()
                .body(CandleEvent[].class));
        return candles == null ? List.of() : Arrays.asList(candles);
    }

    @Override
    public List<CandleEvent> loadHistoricalRange(
            BrokerCode brokerCode,
            long instrumentPairId,
            String symbol,
            String marketCategory,
            TimeframeCode timeframeCode,
            Instant from,
            Instant to
    ) {
        CandleEvent[] candles = retry.execute(() -> restClient.get()
                .uri(uriBuilder -> {
                    var builder = uriBuilder
                            .path(InternalApiPaths.CANDLES_HISTORY)
                            .queryParam(InternalApiParams.BROKER_CODE_PARAM, brokerCode)
                            .queryParam(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM, instrumentPairId)
                            .queryParam(InternalApiParams.SYMBOL_PARAM, symbol)
                            .queryParam(InternalApiParams.TIMEFRAME_CODE_PARAM, timeframeCode)
                            .queryParam(InternalApiParams.FROM_PARAM, from)
                            .queryParam(InternalApiParams.TO_PARAM, to);
                    if (marketCategory != null && !marketCategory.isBlank()) {
                        builder.queryParam(InternalApiParams.MARKET_CATEGORY_PARAM, marketCategory);
                    }
                    return builder.build();
                })
                .retrieve()
                .body(CandleEvent[].class));
        return candles == null ? List.of() : Arrays.asList(candles);
    }

    @Override
    public List<CandleEvent> loadCandlesInRange(
            long instrumentPairId,
            TimeframeCode timeframeCode,
            Instant from,
            Instant to
    ) {
        CandleEvent[] candles = retry.execute(() -> restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path(InternalApiPaths.INTERNAL_CANDLES_RANGE)
                        .queryParam(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM, instrumentPairId)
                        .queryParam(InternalApiParams.TIMEFRAME_CODE_PARAM, timeframeCode)
                        .queryParam(InternalApiParams.FROM_PARAM, from)
                        .queryParam(InternalApiParams.TO_PARAM, to)
                        .build())
                .retrieve()
                .body(CandleEvent[].class));
        return candles == null ? List.of() : Arrays.asList(candles);
    }
}
