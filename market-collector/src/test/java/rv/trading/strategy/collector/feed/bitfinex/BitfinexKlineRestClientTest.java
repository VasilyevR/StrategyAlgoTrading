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
    void mapsH4TimeframeToBitfinex4hEndpoint() {
        Instant hourBoundary = Instant.now().truncatedTo(ChronoUnit.HOURS);
        Instant pastOpenTime = hourBoundary.minus(8, ChronoUnit.HOURS);
        String expectedPath = "/v2/candles/trade:4h:tTESTBTC:TESTUSD/hist";
        String body = "[[%d,100.5,104.2,109.9,95.1,3.75]]".formatted(pastOpenTime.toEpochMilli());
        WIRE_MOCK.stubFor(get(urlPathEqualTo(expectedPath))
                .withQueryParam(BitfinexConstants.LIMIT_KEY, equalTo(Integer.toString(LIMIT)))
                .willReturn(aResponse()
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody(body)));

        List<CandleEvent> candles = createClient().fetchHistoricalKlines(
                INSTRUMENT_PAIR_ID, SYMBOL, TimeframeCode.H4, LIMIT);

        assertThat(candles).hasSize(1);
        assertThat(candles.getFirst().timeframeCode()).isEqualTo(TimeframeCode.H4);
        assertThat(candles.getFirst().closeTime()).isEqualTo(pastOpenTime.plusSeconds(14400));
        WIRE_MOCK.verify(1, getRequestedFor(urlPathEqualTo(expectedPath))
                .withQueryParam(BitfinexConstants.LIMIT_KEY, equalTo(Integer.toString(LIMIT))));
    }

    @Test
    void fetchHistoricalRangePaginatesForwardDeduplicatesAndSortsAscending() {
        Instant from = Instant.parse("2025-01-01T00:00:00Z");
        Instant t1 = from.plus(1, ChronoUnit.MINUTES);
        Instant t2 = from.plus(2, ChronoUnit.MINUTES);
        Instant t3 = from.plus(3, ChronoUnit.MINUTES);
        Instant to = from.plus(4, ChronoUnit.MINUTES);
        String expectedPath = "/v2/candles/trade:1m:tTESTBTC:TESTUSD/hist";

        String page1 = """
                [
                  [%d,100.0,101.0,102.0,99.0,1.0],
                  [%d,101.0,102.0,103.0,100.0,2.0]
                ]
                """.formatted(from.toEpochMilli(), t1.toEpochMilli());

        String page2 = """
                [
                  [%d,101.0,102.0,103.0,100.0,2.0],
                  [%d,102.0,103.0,104.0,101.0,3.0],
                  [%d,103.0,104.0,105.0,102.0,4.0]
                ]
                """.formatted(t1.toEpochMilli(), t2.toEpochMilli(), t3.toEpochMilli());

        WIRE_MOCK.stubFor(get(urlPathEqualTo(expectedPath))
                .withQueryParam(BitfinexConstants.SORT_KEY, equalTo("1"))
                .withQueryParam(BitfinexConstants.START_KEY, equalTo(Long.toString(from.toEpochMilli())))
                .willReturn(aResponse()
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody(page1)));

        WIRE_MOCK.stubFor(get(urlPathEqualTo(expectedPath))
                .withQueryParam(BitfinexConstants.SORT_KEY, equalTo("1"))
                .withQueryParam(BitfinexConstants.START_KEY, equalTo(Long.toString(t1.toEpochMilli() + 1L)))
                .willReturn(aResponse()
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody(page2)));

        WIRE_MOCK.stubFor(get(urlPathEqualTo(expectedPath))
                .withQueryParam(BitfinexConstants.SORT_KEY, equalTo("1"))
                .withQueryParam(BitfinexConstants.START_KEY, equalTo(Long.toString(t3.toEpochMilli() + 1L)))
                .willReturn(aResponse()
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody("[]")));

        List<CandleEvent> candles = createClient().fetchHistoricalRange(
                INSTRUMENT_PAIR_ID, SYMBOL, TimeframeCode.M1, from, to);

        assertThat(candles).extracting(CandleEvent::openTime).containsExactly(from, t1, t2, t3);
        WIRE_MOCK.verify(3, getRequestedFor(urlPathEqualTo(expectedPath))
                .withQueryParam(BitfinexConstants.SORT_KEY, equalTo("1")));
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
