package rv.trading.strategy.collector.feed.bitfinex;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.collector.config.MarketCollectorProperties;
import rv.trading.strategy.collector.feed.HistoricalCandleProvider;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.enums.TimeframeDurations;
import rv.trading.strategy.contracts.event.CandleEvent;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class BitfinexKlineRestClient implements HistoricalCandleProvider {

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

    @Override
    public BrokerCode brokerCode() {
        return BrokerCode.BITFINEX;
    }

    @Override
    public String normalizeMarketCategory(String marketCategory) {
        return BitfinexConstants.DEFAULT_MARKET_CATEGORY;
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

    @Override
    public List<CandleEvent> fetchHistoricalRange(long instrumentPairId,
                                                  String symbol,
                                                  String marketCategory,
                                                  TimeframeCode timeframeCode,
                                                  Instant from,
                                                  Instant to) {
        return fetchHistoricalRange(instrumentPairId, symbol, timeframeCode, from, to);
    }

    public List<CandleEvent> fetchHistoricalRange(long instrumentPairId,
                                                  String symbol,
                                                  TimeframeCode timeframeCode,
                                                  Instant from,
                                                  Instant to) {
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

        long currentStartMillis = from.toEpochMilli();
        long endMillis = to.toEpochMilli();
        Map<Instant, CandleEvent> deduplicated = new LinkedHashMap<>();

        for (int page = 0; page < BitfinexConstants.MAX_RANGE_PAGES && currentStartMillis < endMillis; page++) {
            long pageStartMillis = currentStartMillis;
            JsonNode response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path(path)
                            .queryParam(BitfinexConstants.START_KEY, pageStartMillis)
                            .queryParam(BitfinexConstants.END_KEY, endMillis)
                            .queryParam(BitfinexConstants.LIMIT_KEY, BitfinexConstants.MAX_RANGE_LIMIT)
                            .queryParam(BitfinexConstants.SORT_KEY, BitfinexSortOrder.ASCENDING.value())
                            .build())
                    .retrieve()
                    .body(JsonNode.class);

            List<CandleEvent> pageCandles = parseKlines(response, instrumentPairId, symbol, timeframeCode);
            if (pageCandles.isEmpty()) {
                break;
            }

            Instant latestOpenTime = pageCandles.getLast().openTime();
            for (CandleEvent candle : pageCandles) {
                if (isClosedCandleWithinRange(candle, from, to)) {
                    deduplicated.put(candle.openTime(), candle);
                }
            }

            if (!latestOpenTime.isBefore(to)) {
                break;
            }

            long nextStartMillis = latestOpenTime.toEpochMilli() + 1L;
            if (nextStartMillis <= currentStartMillis) {
                break;
            }
            currentStartMillis = nextStartMillis;
        }

        List<CandleEvent> result = new ArrayList<>(deduplicated.values());
        result.sort(Comparator.comparing(CandleEvent::openTime));
        return result;
    }

    private static boolean isClosedCandleWithinRange(CandleEvent candle, Instant from, Instant to) {
        return candle.closed() && !candle.openTime().isBefore(from) && candle.openTime().isBefore(to);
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
            if (!row.isArray() || row.size() < BitfinexCandleField.MIN_ARRAY_LENGTH) {
                continue;
            }
            Instant openTime = Instant.ofEpochMilli(row.get(BitfinexCandleField.TIMESTAMP.index()).asLong());
            BigDecimal open = toDecimal(row.get(BitfinexCandleField.OPEN.index()));
            BigDecimal close = toDecimal(row.get(BitfinexCandleField.CLOSE.index()));
            BigDecimal high = toDecimal(row.get(BitfinexCandleField.HIGH.index()));
            BigDecimal low = toDecimal(row.get(BitfinexCandleField.LOW.index()));
            BigDecimal volume = toDecimal(row.get(BitfinexCandleField.VOLUME.index()));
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
