package rv.trading.strategy.collector.feed.bitfinex;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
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

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

class BitfinexInstrumentInfoClientTest {

    private static final String PAIR_INFO_FIXTURE = """
            [[
              ["BTCUSD",[1358182043000,null,null,"0.00004","2000.0",null,null,null,0.1,0.05,null,null]],
              ["ETHUSD",[1457539200000,null,null,"0.002","5000.0",null,null,null,0.2,0.1,null,null]],
              ["TESTBTC:TESTUSD",[1592991523941,null,null,"0.00004","2000.0",null,null,null,0.3,0.15,null,null]]
            ]]
            """;

    private static final WireMockServer WIRE_MOCK = new WireMockServer(
            WireMockConfiguration.options().dynamicPort());

    @BeforeEach
    void resetWireMock() {
        if (!WIRE_MOCK.isRunning()) {
            WIRE_MOCK.start();
        }
        WIRE_MOCK.resetAll();
        WIRE_MOCK.stubFor(get(urlPathEqualTo(BitfinexConstants.REST_PAIR_INFO_PATH))
                .willReturn(aResponse()
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody(PAIR_INFO_FIXTURE)));
    }

    @AfterAll
    static void stopWireMock() {
        WIRE_MOCK.stop();
    }

    @Test
    void parsesMarginLeverageAndQuantitiesForBtcUsdAndEthUsd() {
        BitfinexInstrumentInfoClient client = createClient();

        Optional<InstrumentSpecView> btc = client.fetchInstrumentSpec("BTCUSD", InstrumentMarketType.MARGIN);
        Optional<InstrumentSpecView> eth = client.fetchInstrumentSpec("ETHUSD", InstrumentMarketType.MARGIN);

        assertThat(btc).contains(new InstrumentSpecView(
                BrokerCode.BITFINEX,
                "BTCUSD",
                InstrumentMarketType.MARGIN,
                BitfinexConstants.DEFAULT_TICK_SIZE,
                BitfinexConstants.DEFAULT_STEP_SIZE,
                new BigDecimal("0.00004"),
                new BigDecimal("2000").stripTrailingZeros(),
                null,
                10
        ));
        assertThat(eth).contains(new InstrumentSpecView(
                BrokerCode.BITFINEX,
                "ETHUSD",
                InstrumentMarketType.MARGIN,
                BitfinexConstants.DEFAULT_TICK_SIZE,
                BitfinexConstants.DEFAULT_STEP_SIZE,
                new BigDecimal("0.002"),
                new BigDecimal("5000").stripTrailingZeros(),
                null,
                5
        ));
    }

    @Test
    void normalizesTradingSymbolForTestPairMarginAndSpot() {
        BitfinexInstrumentInfoClient client = createClient();

        Optional<InstrumentSpecView> margin = client.fetchInstrumentSpec(
                "tTESTBTC:TESTUSD", InstrumentMarketType.MARGIN);
        Optional<InstrumentSpecView> spot = client.fetchInstrumentSpec(
                "tTESTBTC:TESTUSD", InstrumentMarketType.SPOT);

        assertThat(margin).isPresent();
        assertThat(margin.get().symbol()).isEqualTo("tTESTBTC:TESTUSD");
        assertThat(margin.get().maxLeverage()).isEqualTo(3);

        assertThat(spot).isPresent();
        assertThat(spot.get().symbol()).isEqualTo("tTESTBTC:TESTUSD");
        assertThat(spot.get().maxLeverage()).isNull();
    }

    @Test
    void returnsEmptyForMissingSymbolAndUnsupportedMarketType() {
        BitfinexInstrumentInfoClient client = createClient();

        assertThat(client.fetchInstrumentSpec("UNKNOWNUSD", InstrumentMarketType.MARGIN)).isEmpty();
        assertThat(client.fetchInstrumentSpec("BTCUSD", InstrumentMarketType.LINEAR_PERPETUAL)).isEmpty();
        assertThat(client.fetchInstrumentSpec("BTCUSD", InstrumentMarketType.STOCK)).isEmpty();
        assertThat(client.fetchInstrumentSpec("BTCUSD", null)).isEmpty();
    }

    private BitfinexInstrumentInfoClient createClient() {
        return new BitfinexInstrumentInfoClient(RestClient.builder().baseUrl(WIRE_MOCK.baseUrl()).build());
    }
}
