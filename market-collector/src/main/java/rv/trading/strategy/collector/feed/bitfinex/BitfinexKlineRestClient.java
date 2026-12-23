package rv.trading.strategy.collector.feed.bitfinex;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.collector.config.MarketCollectorProperties;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.enums.TimeframeDurations;
import rv.trading.strategy.contracts.event.CandleEvent;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Component
public class BitfinexKlineRestClient {

    private static final int MTS_INDEX = 0;

    private static final int OPEN_INDEX = 1;

    private static final int CLOSE_INDEX = 2;

    private static final int HIGH_INDEX = 3;

    private static final int LOW_INDEX = 4;

    private static final int VOLUME_INDEX = 5;

    private final RestClient restClient;

    @Autowired
    public BitfinexKlineRestClient(MarketCollectorProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl(properties.getBitfinexRestBaseUrl())
                .build();
    }

    public BitfinexKlineRestClient(RestClient restClient) {
        this.restClient = restClient;
    }

    public List<CandleEvent> fetchHistoricalKlines(long instrumentPairId,
                                                   String symbol,
                                                   TimeframeCode timeframeCode,
                                                   int limit) {
        Optional<String> mappedTimeframe = BitfinexTimeframeMapper.map(timeframeCode);
        if (mappedTimeframe.isEmpty()) {
            return List.of();
        }
        String tradingSymbol = BitfinexSymbolNormalizer.toTradingSymbol(symbol);
        String path = BitfinexConstants.REST_CANDLES_PATH_PREFIX
                + mappedTimeframe.get()
                + BitfinexConstants.KEY_DELIMITER
                + tradingSymbol
                + BitfinexConstants.REST_CANDLES_PATH_SUFFIX;

        JsonNode response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path(path)
                        .queryParam(BitfinexConstants.LIMIT_KEY, Math.max(1, limit))
                        .build())
                .retrieve()
                .body(JsonNode.class);

        return parseKlines(response, instrumentPairId, symbol, timeframeCode);
    }

    private List<CandleEvent> parseKlines(JsonNode response,
                                          long instrumentPairId,
                                          String symbol,
                                          TimeframeCode timeframeCode) {
        List<CandleEvent> candles = new ArrayList<>();
        if (response == null || !response.isArray()) {
            return candles;
        }
        Instant now = Instant.now();
        for (JsonNode row : response) {
            if (!row.isArray() || row.size() < 6) {
                continue;
            }
            Instant openTime = Instant.ofEpochMilli(row.get(MTS_INDEX).asLong());
            BigDecimal open = toDecimal(row.get(OPEN_INDEX));
            BigDecimal close = toDecimal(row.get(CLOSE_INDEX));
            BigDecimal high = toDecimal(row.get(HIGH_INDEX));
            BigDecimal low = toDecimal(row.get(LOW_INDEX));
            BigDecimal volume = toDecimal(row.get(VOLUME_INDEX));
            Instant closeTime = openTime.plus(TimeframeDurations.duration(timeframeCode));
            boolean closed = !closeTime.isAfter(now);
            candles.add(new CandleEvent(
                    instrumentPairId,
                    symbol,
                    timeframeCode,
                    openTime,
                    closeTime,
                    open,
                    high,
                    low,
                    close,
                    volume,
                    closed
            ));
        }
        candles.sort(Comparator.comparing(CandleEvent::openTime));
        return candles;
    }

    private static BigDecimal toDecimal(JsonNode node) {
        if (node.isNumber()) {
            return node.decimalValue();
        }
        return new BigDecimal(node.asString());
    }
}
