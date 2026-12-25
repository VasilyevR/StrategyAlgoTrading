package rv.trading.strategy.collector.feed.bitfinex;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import rv.trading.strategy.collector.config.MarketCollectorProperties;
import rv.trading.strategy.collector.publisher.MarketEventPublisher;
import rv.trading.strategy.collector.service.CandleStorageService;
import rv.trading.strategy.contracts.dto.internal.MarketSubscription;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.contracts.event.TickEvent;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BitfinexMarketDataFeedTest {

    private static final long INSTRUMENT_PAIR_ID = 301L;

    private static final String SYMBOL = "TESTBTC:TESTUSD";

    private static final String TRADING_SYMBOL = "tTESTBTC:TESTUSD";

    private final BitfinexKlineRestClient klineRestClient = mock(BitfinexKlineRestClient.class);

    private final CandleStorageService candleStorageService = mock(CandleStorageService.class);

    private final MarketEventPublisher marketEventPublisher = mock(MarketEventPublisher.class);

    private final MarketCollectorProperties properties = new MarketCollectorProperties();

    private final HttpClient httpClient = mock(HttpClient.class);

    private final WebSocket.Builder webSocketBuilder = mock(WebSocket.Builder.class);

    private final WebSocket webSocket = mock(WebSocket.class);

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    private final AtomicReference<WebSocket.Listener> listenerReference = new AtomicReference<>();

    private final CountDownLatch listenerCaptured = new CountDownLatch(1);

    private BitfinexMarketDataFeed feed;

    @AfterEach
    void stopFeed() {
        if (feed != null) {
            WebSocket.Listener listener = listenerReference.get();
            if (listener != null) {
                listener.onClose(webSocket, WebSocket.NORMAL_CLOSURE, "test-stop");
            }
            feed.stop();
        }
    }

    @Test
    void processesSubscribedTradesTeAndIgnoresTuAndHeartbeat() throws Exception {
        configureWebSocket();
        feed = createFeed();
        feed.start(List.of(subscription(INSTRUMENT_PAIR_ID, SYMBOL, List.of(TimeframeCode.M1))));
        assertThat(listenerCaptured.await(2, TimeUnit.SECONDS)).isTrue();

        feed.processMessage(
                "{\"event\":\"subscribed\",\"channel\":\"trades\",\"chanId\":10,\"symbol\":\"tTESTBTC:TESTUSD\"}");
        long tradeTs = 1_764_000_000_000L;
        feed.processMessage("[10,\"hb\"]");
        feed.processMessage("[10,\"tu\",[1," + tradeTs + ",0.5,47000.25]]");
        feed.processMessage("[10,\"te\",[2," + tradeTs + ",-0.75,47123.5]]");

        ArgumentCaptor<TickEvent> tickCaptor = ArgumentCaptor.forClass(TickEvent.class);
        verify(marketEventPublisher, times(1)).publish(tickCaptor.capture());
        TickEvent tick = tickCaptor.getValue();
        assertThat(tick.instrumentPairId()).isEqualTo(INSTRUMENT_PAIR_ID);
        assertThat(tick.symbol()).isEqualTo(SYMBOL);
        assertThat(tick.lastPrice()).isEqualByComparingTo(new BigDecimal("47123.5"));
        assertThat(tick.timestamp()).isEqualTo(Instant.ofEpochMilli(tradeTs));
    }

    @Test
    void closesPreviousCandleOnRolloverAndTracksSnapshot() throws Exception {
        configureWebSocket();
        feed = createFeed();
        feed.start(List.of(subscription(INSTRUMENT_PAIR_ID, SYMBOL, List.of(TimeframeCode.M1))));
        assertThat(listenerCaptured.await(2, TimeUnit.SECONDS)).isTrue();

        feed.processMessage(
                "{\"event\":\"subscribed\",\"channel\":\"candles\",\"chanId\":20,\"key\":\"trade:1m:tTESTBTC:TESTUSD\"}");

        Instant base = Instant.now().truncatedTo(ChronoUnit.MINUTES);
        Instant older = base.minus(2, ChronoUnit.MINUTES);
        Instant current = base;
        Instant next = base.plus(1, ChronoUnit.MINUTES);

        String snapshot = "[20,[[%d,100.0,101.0,102.0,99.0,1.0],[%d,101.0,102.0,103.0,100.0,2.0]]]"
                .formatted(current.toEpochMilli(), older.toEpochMilli());
        feed.processMessage(snapshot);
        verify(candleStorageService, times(1)).upsertCandle(any(CandleEvent.class));
        verify(marketEventPublisher, never()).publish(any(CandleEvent.class));

        String sameMinuteUpdate = "[20,[%d,100.0,104.0,106.0,98.0,5.5]]".formatted(current.toEpochMilli());
        feed.processMessage(sameMinuteUpdate);
        verify(marketEventPublisher, never()).publish(any(CandleEvent.class));

        String rolloverUpdate = "[20,[%d,104.0,105.0,107.0,103.0,1.2]]".formatted(next.toEpochMilli());
        feed.processMessage(rolloverUpdate);

        ArgumentCaptor<CandleEvent> candleCaptor = ArgumentCaptor.forClass(CandleEvent.class);
        verify(marketEventPublisher, times(1)).publish(candleCaptor.capture());
        CandleEvent closed = candleCaptor.getValue();
        assertThat(closed.openTime()).isEqualTo(current);
        assertThat(closed.open()).isEqualByComparingTo(new BigDecimal("100.0"));
        assertThat(closed.close()).isEqualByComparingTo(new BigDecimal("104.0"));
        assertThat(closed.high()).isEqualByComparingTo(new BigDecimal("106.0"));
        assertThat(closed.low()).isEqualByComparingTo(new BigDecimal("98.0"));
        assertThat(closed.volume()).isEqualByComparingTo(new BigDecimal("5.5"));
        assertThat(closed.closed()).isTrue();
        verify(candleStorageService, times(2)).upsertCandle(any(CandleEvent.class));
    }

    @Test
    void triggersBackfillForNewlyAddedSubscriptionPairs() throws Exception {
        configureWebSocket();
        feed = createFeed();
        CandleEvent initialCandle = candle(INSTRUMENT_PAIR_ID, SYMBOL, Instant.parse("2025-01-01T10:00:00Z"));
        CandleEvent addedCandle = candle(302L, "TESTETH:TESTUSD", Instant.parse("2025-01-01T10:05:00Z"));
        when(klineRestClient.fetchHistoricalKlines(INSTRUMENT_PAIR_ID, SYMBOL, TimeframeCode.M1, 5))
                .thenReturn(List.of(initialCandle));
        when(klineRestClient.fetchHistoricalKlines(INSTRUMENT_PAIR_ID, SYMBOL, TimeframeCode.H4, 5))
                .thenReturn(List.of(initialCandle));
        when(klineRestClient.fetchHistoricalKlines(302L, "TESTETH:TESTUSD", TimeframeCode.M5, 5))
                .thenReturn(List.of(addedCandle));

        feed.start(List.of(subscription(INSTRUMENT_PAIR_ID, SYMBOL, List.of(TimeframeCode.M1, TimeframeCode.H4))));
        assertThat(listenerCaptured.await(2, TimeUnit.SECONDS)).isTrue();
        verify(klineRestClient, timeout(2000)).fetchHistoricalKlines(INSTRUMENT_PAIR_ID, SYMBOL, TimeframeCode.M1, 5);
        verify(klineRestClient, timeout(2000)).fetchHistoricalKlines(INSTRUMENT_PAIR_ID, SYMBOL, TimeframeCode.H4, 5);

        feed.updateSubscriptions(List.of(
                subscription(INSTRUMENT_PAIR_ID, SYMBOL, List.of(TimeframeCode.M1)),
                subscription(302L, "TESTETH:TESTUSD", List.of(TimeframeCode.M5))
        ));

        verify(klineRestClient, timeout(2000)).fetchHistoricalKlines(302L, "TESTETH:TESTUSD", TimeframeCode.M5, 5);
        verify(candleStorageService, timeout(2000)).upsertCandle(addedCandle);
    }

    private BitfinexMarketDataFeed createFeed() {
        properties.setBitfinexWebSocketBaseUrl("wss://example.test/ws/2");
        properties.setBackfillLimit(5);
        properties.setHeartbeatIntervalSeconds(1);
        properties.setReconnectInitialDelayMillis(1);
        properties.setReconnectMaxDelayMillis(2);
        return new BitfinexMarketDataFeed(
                klineRestClient, candleStorageService, marketEventPublisher, properties,
                httpClient, objectMapper);
    }

    private void configureWebSocket() {
        when(httpClient.newWebSocketBuilder()).thenReturn(webSocketBuilder);
        when(webSocket.sendText(any(CharSequence.class), anyBoolean()))
                .thenReturn(CompletableFuture.completedFuture(webSocket));
        doAnswer(invocation -> {
            WebSocket.Listener listener = listenerReference.get();
            if (listener != null) {
                listener.onClose(webSocket, invocation.getArgument(0), invocation.getArgument(1));
            }
            return CompletableFuture.completedFuture(webSocket);
        }).when(webSocket).sendClose(anyInt(), anyString());
        doAnswer(invocation -> {
            listenerReference.set(invocation.getArgument(1));
            listenerCaptured.countDown();
            return CompletableFuture.completedFuture(webSocket);
        }).when(webSocketBuilder).buildAsync(any(URI.class), any(WebSocket.Listener.class));
    }

    private static MarketSubscription subscription(long pairId, String symbol, List<TimeframeCode> timeframes) {
        return Instancio.of(MarketSubscription.class)
                .set(Select.field(MarketSubscription.class, "instrumentPairId"), pairId)
                .set(Select.field(MarketSubscription.class, "brokerCode"), BrokerCode.BITFINEX)
                .set(Select.field(MarketSubscription.class, "symbol"), symbol)
                .set(Select.field(MarketSubscription.class, "marketCategory"), "MARGIN")
                .set(Select.field(MarketSubscription.class, "timeframes"), timeframes)
                .create();
    }

    private static CandleEvent candle(long pairId, String symbol, Instant openTime) {
        return Instancio.of(CandleEvent.class)
                .set(Select.field(CandleEvent.class, "instrumentPairId"), pairId)
                .set(Select.field(CandleEvent.class, "symbol"), symbol)
                .set(Select.field(CandleEvent.class, "timeframeCode"), TimeframeCode.M1)
                .set(Select.field(CandleEvent.class, "openTime"), openTime)
                .set(Select.field(CandleEvent.class, "closeTime"), openTime.plusSeconds(60))
                .set(Select.field(CandleEvent.class, "closed"), true)
                .create();
    }
}
