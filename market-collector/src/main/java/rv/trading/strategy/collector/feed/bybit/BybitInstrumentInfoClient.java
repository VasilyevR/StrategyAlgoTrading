package rv.trading.strategy.collector.feed.bybit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import rv.trading.strategy.collector.config.MarketCollectorProperties;
import rv.trading.strategy.contracts.dto.internal.InstrumentSpecView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Optional;

@Component
public class BybitInstrumentInfoClient {

    private final RestClient restClient;

    @Autowired
    public BybitInstrumentInfoClient(MarketCollectorProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl(properties.getBybitRestBaseUrl())
                .build();
    }

    public BybitInstrumentInfoClient(RestClient restClient) {
        this.restClient = restClient;
    }

    public Optional<InstrumentSpecView> fetchInstrumentSpec(String symbol, InstrumentMarketType marketType) {
        Optional<String> category = categoryFor(marketType);
        if (category.isEmpty()) {
            return Optional.empty();
        }

        JsonNode response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path(BybitConstants.REST_INSTRUMENTS_INFO_PATH)
                        .queryParam(BybitConstants.CATEGORY_KEY, category.get())
                        .queryParam(BybitConstants.SYMBOL_KEY, symbol)
                        .build())
                .retrieve()
                .body(JsonNode.class);

        return parseInstrumentSpec(response, symbol, marketType);
    }

    private Optional<InstrumentSpecView> parseInstrumentSpec(JsonNode response,
                                                             String symbol,
                                                             InstrumentMarketType marketType) {
        if (response == null || response.path(BybitConstants.RET_CODE_KEY).asInt(-1) != 0) {
            return Optional.empty();
        }

        JsonNode instruments = response.path(BybitConstants.RESULT_KEY).path(BybitConstants.LIST_KEY);
        if (!instruments.isArray() || instruments.isEmpty()) {
            return Optional.empty();
        }

        JsonNode instrument = instruments.get(0);
        Optional<BigDecimal> tickSize = positiveDecimal(instrument.path(BybitConstants.PRICE_FILTER_KEY)
                .path(BybitConstants.TICK_SIZE_KEY));
        JsonNode lotSizeFilter = instrument.path(BybitConstants.LOT_SIZE_FILTER_KEY);
        Optional<BigDecimal> stepSize = positiveDecimal(lotSizeFilter.path(BybitConstants.QTY_STEP_KEY))
                .or(() -> positiveDecimal(lotSizeFilter.path(BybitConstants.BASE_PRECISION_KEY)));
        BigDecimal minOrderQty = positiveDecimal(lotSizeFilter.path(BybitConstants.MIN_ORDER_QTY_KEY)).orElse(null);
        BigDecimal maxOrderQty = positiveDecimal(lotSizeFilter.path(BybitConstants.MAX_ORDER_QTY_KEY)).orElse(null);
        BigDecimal minNotionalValue = positiveDecimal(lotSizeFilter.path(BybitConstants.MIN_NOTIONAL_VALUE_KEY))
                .or(() -> positiveDecimal(lotSizeFilter.path(BybitConstants.MIN_ORDER_AMT_KEY)))
                .orElse(null);
        Integer maxLeverage = positiveFlooredInt(instrument.path(BybitConstants.LEVERAGE_FILTER_KEY)
                .path(BybitConstants.MAX_LEVERAGE_KEY))
                .orElse(null);

        return tickSize.flatMap(tick -> stepSize.map(step -> new InstrumentSpecView(
                BrokerCode.BYBIT,
                symbol,
                marketType,
                tick,
                step,
                minOrderQty,
                maxOrderQty,
                minNotionalValue,
                maxLeverage
        )));
    }

    private Optional<Integer> positiveFlooredInt(JsonNode value) {
        if (value.isMissingNode() || value.isNull()) {
            return Optional.empty();
        }
        try {
            String textValue = value.asString();
            if (textValue == null || textValue.isBlank()) {
                return Optional.empty();
            }
            int floored = new BigDecimal(textValue).setScale(0, RoundingMode.DOWN).intValueExact();
            return floored >= 1 ? Optional.of(floored) : Optional.empty();
        } catch (ArithmeticException | NumberFormatException exception) {
            return Optional.empty();
        }
    }

    private Optional<BigDecimal> positiveDecimal(JsonNode value) {
        if (value.isMissingNode() || value.isNull()) {
            return Optional.empty();
        }

        try {
            String textValue = value.asString();
            if (textValue == null || textValue.isBlank()) {
                return Optional.empty();
            }
            BigDecimal decimal = new BigDecimal(textValue).stripTrailingZeros();
            return decimal.signum() > 0 ? Optional.of(decimal) : Optional.empty();
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    private static Optional<String> categoryFor(InstrumentMarketType marketType) {
        if (marketType == null) {
            return Optional.empty();
        }
        return switch (marketType) {
            case SPOT -> Optional.of(BybitConstants.SPOT_CATEGORY);
            case LINEAR_PERPETUAL -> Optional.of(BybitConstants.LINEAR_CATEGORY);
            case STOCK, MARGIN -> Optional.empty();
        };
    }
}
