package rv.trading.strategy.collector.feed.bybit;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.contracts.dto.internal.InstrumentSpecView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;

import java.math.BigDecimal;
import java.util.Optional;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

class BybitInstrumentInfoClientTest {

    private static final String SYMBOL = "BTCUSDT";

    private static final WireMockServer WIRE_MOCK = new WireMockServer(
            com.github.tomakehurst.wiremock.core.WireMockConfiguration.options().dynamicPort());

    @BeforeEach
    void resetWireMock() {
        if (!WIRE_MOCK.isRunning()) {
            WIRE_MOCK.start();
        }
        WIRE_MOCK.resetAll();
    }

    @AfterAll
    static void stopWireMock() {
        WIRE_MOCK.stop();
    }

    @Test
    void fetchesLinearInstrumentSpecAndStripsTrailingZeros() {
        WIRE_MOCK.stubFor(get(urlPathEqualTo(BybitConstants.REST_INSTRUMENTS_INFO_PATH))
                .withQueryParam(BybitConstants.CATEGORY_KEY, equalTo(BybitConstants.LINEAR_CATEGORY))
                .withQueryParam(BybitConstants.SYMBOL_KEY, equalTo(SYMBOL))
                .willReturn(jsonResponse(linearInstrumentResponse())));

        Optional<InstrumentSpecView> result = createClient()
                .fetchInstrumentSpec(SYMBOL, InstrumentMarketType.LINEAR_PERPETUAL);

        assertThat(result).contains(new InstrumentSpecView(BrokerCode.BYBIT, SYMBOL,
                InstrumentMarketType.LINEAR_PERPETUAL, new BigDecimal("0.01"), new BigDecimal("0.001"),
                new BigDecimal("0.01"), new BigDecimal("100").stripTrailingZeros(), new BigDecimal("5"), 75));
        WIRE_MOCK.verify(getRequestedFor(urlPathEqualTo(BybitConstants.REST_INSTRUMENTS_INFO_PATH))
                .withQueryParam(BybitConstants.CATEGORY_KEY, equalTo(BybitConstants.LINEAR_CATEGORY))
                .withQueryParam(BybitConstants.SYMBOL_KEY, equalTo(SYMBOL)));
    }

    @Test
    void fetchesSpotInstrumentSpec() {
        WIRE_MOCK.stubFor(get(urlPathEqualTo(BybitConstants.REST_INSTRUMENTS_INFO_PATH))
                .withQueryParam(BybitConstants.CATEGORY_KEY, equalTo(BybitConstants.SPOT_CATEGORY))
                .withQueryParam(BybitConstants.SYMBOL_KEY, equalTo(SYMBOL))
                .willReturn(jsonResponse(spotInstrumentResponse())));

        Optional<InstrumentSpecView> result = createClient()
                .fetchInstrumentSpec(SYMBOL, InstrumentMarketType.SPOT);

        assertThat(result).contains(new InstrumentSpecView(BrokerCode.BYBIT, SYMBOL,
                InstrumentMarketType.SPOT, new BigDecimal("0.1"), new BigDecimal("0.00001"),
                new BigDecimal("0.0001"), new BigDecimal("2"), new BigDecimal("10").stripTrailingZeros(), null));
        WIRE_MOCK.verify(getRequestedFor(urlPathEqualTo(BybitConstants.REST_INSTRUMENTS_INFO_PATH))
                .withQueryParam(BybitConstants.CATEGORY_KEY, equalTo(BybitConstants.SPOT_CATEGORY))
                .withQueryParam(BybitConstants.SYMBOL_KEY, equalTo(SYMBOL)));
    }

    @Test
    void returnsEmptyWhenInstrumentListIsEmpty() {
        WIRE_MOCK.stubFor(get(urlPathEqualTo(BybitConstants.REST_INSTRUMENTS_INFO_PATH))
                .willReturn(jsonResponse("{\"retCode\":0,\"result\":{\"list\":[]}}")));

        Optional<InstrumentSpecView> result = createClient()
                .fetchInstrumentSpec(SYMBOL, InstrumentMarketType.LINEAR_PERPETUAL);

        assertThat(result).isEmpty();
    }

    private BybitInstrumentInfoClient createClient() {
        return new BybitInstrumentInfoClient(RestClient.builder().baseUrl(WIRE_MOCK.baseUrl()).build());
    }

    private static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder jsonResponse(String body) {
        return com.github.tomakehurst.wiremock.client.WireMock.aResponse()
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withBody(body);
    }

    private static String linearInstrumentResponse() {
        return """
                {"retCode":0,"result":{"list":[{"priceFilter":{"tickSize":"0.010000"},
                "lotSizeFilter":{"qtyStep":"0.001000","basePrecision":"0.1",
                "minOrderQty":"0.010000","maxOrderQty":"100.000","minNotionalValue":"5.000"},
                "leverageFilter":{"maxLeverage":"75.00"}}]}}
                """;
    }

    private static String spotInstrumentResponse() {
        return """
                {"retCode":0,"result":{"list":[{"priceFilter":{"tickSize":"0.1000"},
                "lotSizeFilter":{"basePrecision":"0.00001000","minOrderQty":"0.000100",
                "maxOrderQty":"2.000","minOrderAmt":"10.000"}}]}}
                """;
    }
}
