package rv.trading.strategy.engine.core.adapter;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpMarketHistoryAdapterTest {
    private static final String INTERNAL_TOKEN = "collector-shared-token";
    private static final long INSTRUMENT_PAIR_ID = 53L;
    private static final int CANDLE_LIMIT = 25;
    private static final String CANDLE_SYMBOL = "ETHUSDT";
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().findAndAddModules().build();

    private WireMockServer wireMock;
    private CandleEvent candle;
    private HttpMarketHistoryAdapter adapter;

    @BeforeEach
    void startWireMockAndAdapter() {
        wireMock = new WireMockServer(options().dynamicPort());
        wireMock.start();
        candle = Instancio.of(CandleEvent.class)
                .set(Select.field(CandleEvent.class, "instrumentPairId"), INSTRUMENT_PAIR_ID)
                .set(Select.field(CandleEvent.class, "symbol"), CANDLE_SYMBOL)
                .set(Select.field(CandleEvent.class, "timeframeCode"), TimeframeCode.M5)
                .set(Select.field(CandleEvent.class, "openTime"), Instant.parse("2026-01-02T03:04:00Z"))
                .set(Select.field(CandleEvent.class, "closeTime"), Instant.parse("2026-01-02T03:09:00Z"))
                .set(Select.field(CandleEvent.class, "open"), new BigDecimal("100.1"))
                .set(Select.field(CandleEvent.class, "high"), new BigDecimal("101.2"))
                .set(Select.field(CandleEvent.class, "low"), new BigDecimal("99.8"))
                .set(Select.field(CandleEvent.class, "close"), new BigDecimal("100.9"))
                .set(Select.field(CandleEvent.class, "volume"), new BigDecimal("12.5"))
                .set(Select.field(CandleEvent.class, "closed"), true)
                .create();
        wireMock.stubFor(get(urlPathEqualTo(HttpMarketHistoryAdapter.CANDLES_PATH))
                .willReturn(aResponse().withStatus(200).withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody(JSON_MAPPER.writeValueAsString(List.of(candle)))));
        RestClient restClient = RestClient.builder()
                .baseUrl(wireMock.baseUrl())
                .defaultHeader(InternalApiHeaders.INTERNAL_TOKEN, INTERNAL_TOKEN)
                .build();
        adapter = new HttpMarketHistoryAdapter(restClient, 0L);
    }

    @AfterEach
    void stopWireMock() {
        wireMock.stop();
    }

    @Test
    void requestsCandlesWithQueryParametersAndDeserializesEvents() {
        List<CandleEvent> candles = adapter.loadRecentCandles(INSTRUMENT_PAIR_ID, TimeframeCode.M5, CANDLE_LIMIT);

        assertThat(candles).containsExactly(candle);
        wireMock.verify(getRequestedFor(urlPathEqualTo(HttpMarketHistoryAdapter.CANDLES_PATH))
                .withQueryParam(HttpMarketHistoryAdapter.INSTRUMENT_PAIR_ID_PARAM,
                        equalTo(Long.toString(INSTRUMENT_PAIR_ID)))
                .withQueryParam(HttpMarketHistoryAdapter.TIMEFRAME_CODE_PARAM, equalTo(TimeframeCode.M5.name()))
                .withQueryParam(HttpMarketHistoryAdapter.LIMIT_PARAM, equalTo(Integer.toString(CANDLE_LIMIT)))
                .withHeader(InternalApiHeaders.INTERNAL_TOKEN, equalTo(INTERNAL_TOKEN)));
    }

    @Test
    void retriesOnServerErrorAndSucceedsOnLaterAttempt() {
        wireMock.resetAll();
        wireMock.stubFor(get(urlPathEqualTo(HttpMarketHistoryAdapter.CANDLES_PATH))
                .inScenario("retry-503")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(503))
                .willSetStateTo("recovered"));
        wireMock.stubFor(get(urlPathEqualTo(HttpMarketHistoryAdapter.CANDLES_PATH))
                .inScenario("retry-503")
                .whenScenarioStateIs("recovered")
                .willReturn(aResponse().withStatus(200)
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody(JSON_MAPPER.writeValueAsString(List.of(candle)))));

        List<CandleEvent> candles = adapter.loadRecentCandles(INSTRUMENT_PAIR_ID, TimeframeCode.M5, CANDLE_LIMIT);

        assertThat(candles).containsExactly(candle);
        wireMock.verify(2, getRequestedFor(urlPathEqualTo(HttpMarketHistoryAdapter.CANDLES_PATH)));
    }

    @Test
    void doesNotRetryOnNotFound() {
        wireMock.resetAll();
        wireMock.stubFor(get(urlPathEqualTo(HttpMarketHistoryAdapter.CANDLES_PATH))
                .willReturn(aResponse().withStatus(404)));

        assertThatThrownBy(() -> adapter.loadRecentCandles(INSTRUMENT_PAIR_ID, TimeframeCode.M5, CANDLE_LIMIT))
                .isInstanceOf(HttpClientErrorException.NotFound.class);
        wireMock.verify(1, getRequestedFor(urlPathEqualTo(HttpMarketHistoryAdapter.CANDLES_PATH)));
    }

    @Test
    void requestsHistoricalRangeWithQueryParametersAndDeserializesEvents() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-01-03T00:00:00Z");
        wireMock.stubFor(get(urlPathEqualTo(InternalApiPaths.CANDLES_HISTORY))
                .willReturn(aResponse().withStatus(200)
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody(JSON_MAPPER.writeValueAsString(List.of(candle)))));

        List<CandleEvent> candles = adapter.loadHistoricalRange(
                BrokerCode.BYBIT,
                INSTRUMENT_PAIR_ID,
                CANDLE_SYMBOL,
                "linear",
                TimeframeCode.M5,
                from,
                to
        );

        assertThat(candles).containsExactly(candle);
        wireMock.verify(getRequestedFor(urlPathEqualTo(InternalApiPaths.CANDLES_HISTORY))
                .withQueryParam(InternalApiParams.BROKER_CODE_PARAM, equalTo(BrokerCode.BYBIT.name()))
                .withQueryParam(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM, equalTo(Long.toString(INSTRUMENT_PAIR_ID)))
                .withQueryParam(InternalApiParams.SYMBOL_PARAM, equalTo(CANDLE_SYMBOL))
                .withQueryParam(InternalApiParams.MARKET_CATEGORY_PARAM, equalTo("linear"))
                .withQueryParam(InternalApiParams.TIMEFRAME_CODE_PARAM, equalTo(TimeframeCode.M5.name()))
                .withQueryParam(InternalApiParams.FROM_PARAM, equalTo(from.toString()))
                .withQueryParam(InternalApiParams.TO_PARAM, equalTo(to.toString()))
                .withHeader(InternalApiHeaders.INTERNAL_TOKEN, equalTo(INTERNAL_TOKEN)));
    }

    @Test
    void requestsCandlesInRangeWithQueryParametersAndDeserializesEvents() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-01-03T00:00:00Z");
        wireMock.stubFor(get(urlPathEqualTo(InternalApiPaths.INTERNAL_CANDLES_RANGE))
                .willReturn(aResponse().withStatus(200)
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody(JSON_MAPPER.writeValueAsString(List.of(candle)))));

        List<CandleEvent> candles = adapter.loadCandlesInRange(INSTRUMENT_PAIR_ID, TimeframeCode.M5, from, to);

        assertThat(candles).containsExactly(candle);
        wireMock.verify(getRequestedFor(urlPathEqualTo(InternalApiPaths.INTERNAL_CANDLES_RANGE))
                .withQueryParam(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM, equalTo(Long.toString(INSTRUMENT_PAIR_ID)))
                .withQueryParam(InternalApiParams.TIMEFRAME_CODE_PARAM, equalTo(TimeframeCode.M5.name()))
                .withQueryParam(InternalApiParams.FROM_PARAM, equalTo(from.toString()))
                .withQueryParam(InternalApiParams.TO_PARAM, equalTo(to.toString()))
                .withHeader(InternalApiHeaders.INTERNAL_TOKEN, equalTo(INTERNAL_TOKEN)));
    }
}
