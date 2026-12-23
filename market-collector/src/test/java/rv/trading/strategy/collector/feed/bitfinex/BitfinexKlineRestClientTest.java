package rv.trading.strategy.collector.feed.bitfinex;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

class BitfinexKlineRestClientTest {

    private static final long INSTRUMENT_PAIR_ID = 202L;

    private static final String SYMBOL = "TESTBTC:TESTUSD";

    private static final int LIMIT = 2;

    private static final WireMockServer WIRE_MOCK = new WireMockServer(
            WireMockConfiguration.options().dynamicPort());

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
    void mapsBitfinexOhlcPositionsSortsAscendingAndSetsClosedFlag() {
        Instant minuteBoundary = Instant.now().truncatedTo(ChronoUnit.MINUTES);
        Instant pastOpenTime = minuteBoundary.minus(10, ChronoUnit.MINUTES);
        Instant futureOpenTime = minuteBoundary.plus(5, ChronoUnit.MINUTES);
        String expectedPath = "/v2/candles/trade:1m:tTESTBTC:TESTUSD/hist";
        WIRE_MOCK.stubFor(get(urlPathEqualTo(expectedPath))
                .withQueryParam(BitfinexConstants.LIMIT_KEY, equalTo(Integer.toString(LIMIT)))
                .willReturn(aResponse()
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody(candlesFixture(futureOpenTime, pastOpenTime))));

        List<CandleEvent> candles = createClient().fetchHistoricalKlines(
                INSTRUMENT_PAIR_ID, SYMBOL, TimeframeCode.M1, LIMIT);

        assertThat(candles).hasSize(2);
        assertThat(candles).extracting(CandleEvent::openTime).containsExactly(pastOpenTime, futureOpenTime);

        CandleEvent past = candles.getFirst();
        assertThat(past.instrumentPairId()).isEqualTo(INSTRUMENT_PAIR_ID);
        assertThat(past.symbol()).isEqualTo(SYMBOL);
        assertThat(past.timeframeCode()).isEqualTo(TimeframeCode.M1);
        assertThat(past.closeTime()).isEqualTo(pastOpenTime.plusSeconds(60));
        assertThat(past.open()).isEqualByComparingTo(new BigDecimal("100.5"));
        assertThat(past.close()).isEqualByComparingTo(new BigDecimal("104.2"));
        assertThat(past.high()).isEqualByComparingTo(new BigDecimal("109.9"));
        assertThat(past.low()).isEqualByComparingTo(new BigDecimal("95.1"));
        assertThat(past.volume()).isEqualByComparingTo(new BigDecimal("3.75"));
        assertThat(past.closed()).isTrue();

        assertThat(candles.getLast().closed()).isFalse();
        WIRE_MOCK.verify(getRequestedFor(urlPathEqualTo(expectedPath))
                .withQueryParam(BitfinexConstants.LIMIT_KEY, equalTo(Integer.toString(LIMIT))));
    }

    @Test
    void returnsEmptyListForUnsupportedH4Timeframe() {
        List<CandleEvent> candles = createClient().fetchHistoricalKlines(
                INSTRUMENT_PAIR_ID, SYMBOL, TimeframeCode.H4, LIMIT);

        assertThat(candles).isEmpty();
        WIRE_MOCK.verify(0, getRequestedFor(urlPathEqualTo("/v2/candles/trade:4h:tTESTBTC:TESTUSD/hist")));
    }

    private BitfinexKlineRestClient createClient() {
        return new BitfinexKlineRestClient(RestClient.builder().baseUrl(WIRE_MOCK.baseUrl()).build());
    }

    private static String candlesFixture(Instant newerOpenTime, Instant olderOpenTime) {
        return """
                [
                  [%d,200.1,203.4,205.6,198.2,5.5],
                  [%d,100.5,104.2,109.9,95.1,3.75]
                ]
                """.formatted(newerOpenTime.toEpochMilli(), olderOpenTime.toEpochMilli());
    }
}
