package rv.trading.strategy.collector.feed.bitfinex;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.collector.config.MarketCollectorProperties;
import rv.trading.strategy.contracts.dto.internal.InstrumentSpecView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Optional;

@Component
public class BitfinexInstrumentInfoClient {

    private static final int MIN_ORDER_QTY_INDEX = 3;

    private static final int MAX_ORDER_QTY_INDEX = 4;

    private static final int INITIAL_MARGIN_INDEX = 8;

    private final RestClient restClient;

    @Autowired
    public BitfinexInstrumentInfoClient(MarketCollectorProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl(properties.getBitfinexRestBaseUrl())
                .build();
    }

    public BitfinexInstrumentInfoClient(RestClient restClient) {
        this.restClient = restClient;
    }

    public Optional<InstrumentSpecView> fetchInstrumentSpec(String symbol, InstrumentMarketType marketType) {
        if (!isSupportedMarketType(marketType)) {
            return Optional.empty();
        }
        String targetPair = BitfinexSymbolNormalizer.toConfigPair(symbol);
        if (targetPair.isEmpty()) {
            return Optional.empty();
        }

        JsonNode response = restClient.get()
                .uri(BitfinexConstants.REST_PAIR_INFO_PATH)
                .retrieve()
                .body(JsonNode.class);

        return parseInstrumentSpec(response, symbol, targetPair, marketType);
    }

    private Optional<InstrumentSpecView> parseInstrumentSpec(JsonNode response,
                                                             String originalSymbol,
                                                             String targetPair,
                                                             InstrumentMarketType marketType) {
        if (response == null || !response.isArray() || response.isEmpty()) {
            return Optional.empty();
        }
        JsonNode entries = response.get(0);
        if (!entries.isArray()) {
            return Optional.empty();
        }
        for (JsonNode entry : entries) {
            if (!entry.isArray() || entry.size() < 2) {
                continue;
            }
            String pairName = textValue(entry.get(0));
            if (pairName == null || !pairName.equalsIgnoreCase(targetPair)) {
                continue;
            }
            JsonNode info = entry.get(1);
            if (!info.isArray()) {
                return Optional.empty();
            }
            BigDecimal minOrderQty = positiveDecimal(info.get(MIN_ORDER_QTY_INDEX)).orElse(null);
            BigDecimal maxOrderQty = positiveDecimal(info.get(MAX_ORDER_QTY_INDEX)).orElse(null);
            Integer maxLeverage = marketType == InstrumentMarketType.MARGIN
                    ? maxLeverageFromInitialMargin(info.get(INITIAL_MARGIN_INDEX)).orElse(null)
                    : null;
            return Optional.of(new InstrumentSpecView(
                    BrokerCode.BITFINEX,
                    originalSymbol,
                    marketType,
                    BitfinexConstants.DEFAULT_TICK_SIZE,
                    BitfinexConstants.DEFAULT_STEP_SIZE,
                    minOrderQty,
                    maxOrderQty,
                    null,
                    maxLeverage
            ));
        }
        return Optional.empty();
    }

    private static boolean isSupportedMarketType(InstrumentMarketType marketType) {
        return marketType == InstrumentMarketType.SPOT || marketType == InstrumentMarketType.MARGIN;
    }

    private static Optional<Integer> maxLeverageFromInitialMargin(JsonNode value) {
        return positiveDecimal(value).flatMap(initialMargin -> {
            try {
                int leverage = BigDecimal.ONE.divide(initialMargin, 0, RoundingMode.DOWN).intValueExact();
                return leverage >= 1 ? Optional.of(leverage) : Optional.empty();
            } catch (ArithmeticException exception) {
                return Optional.empty();
            }
        });
    }

    private static Optional<BigDecimal> positiveDecimal(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()) {
            return Optional.empty();
        }
        try {
            BigDecimal decimal = value.isNumber()
                    ? value.decimalValue()
                    : parseDecimalString(value.asString());
            if (decimal == null || decimal.signum() <= 0) {
                return Optional.empty();
            }
            return Optional.of(decimal.stripTrailingZeros());
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    private static BigDecimal parseDecimalString(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return new BigDecimal(text.trim());
    }

    private static String textValue(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull() || !value.isString()) {
            return null;
        }
        return value.asString();
    }
}
