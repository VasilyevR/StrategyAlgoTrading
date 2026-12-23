package rv.trading.strategy.collector.feed.bitfinex;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import rv.trading.strategy.collector.config.MarketCollectorProperties;
import rv.trading.strategy.collector.feed.ExchangeMarketDataFeed;
import rv.trading.strategy.collector.publisher.MarketEventPublisher;
import rv.trading.strategy.collector.service.CandleStorageService;
import rv.trading.strategy.contracts.dto.internal.MarketSubscription;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.enums.TimeframeDurations;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.contracts.event.TickEvent;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

@Slf4j
@Component
public class BitfinexMarketDataFeed implements ExchangeMarketDataFeed {

    private static final int RECONNECT_BACKFILL_LIMIT = 5;

    private static final int TRADE_MTS_INDEX = 1;

    private static final int TRADE_PRICE_INDEX = 3;

    private static final int CANDLE_MTS_INDEX = 0;

    private static final int CANDLE_OPEN_INDEX = 1;

    private static final int CANDLE_CLOSE_INDEX = 2;

    private static final int CANDLE_HIGH_INDEX = 3;

    private static final int CANDLE_LOW_INDEX = 4;

    private static final int CANDLE_VOLUME_INDEX = 5;

    private final BitfinexKlineRestClient klineRestClient;

    private final CandleStorageService candleStorageService;

    private final MarketEventPublisher marketEventPublisher;

    private final MarketCollectorProperties properties;

    private final HttpClient httpClient;

    private final ObjectMapper objectMapper;

    private final ExecutorService executor;

    private final ReentrantLock stateLock = new ReentrantLock();

    private final AtomicBoolean connecting = new AtomicBoolean(false);

    private final AtomicLong pingSequence = new AtomicLong(0);

    private final ConcurrentHashMap<String, MarketSubscription> tradeSubscriptionsByTradingSymbol =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, CandleChannelTarget> candleSubscriptionsByKey =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<Integer, ChannelBinding> chanIdToChannel = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, Integer> channelKeyToChanId = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, CandleEvent> currentCandlesByKey = new ConcurrentHashMap<>();

    private volatile WebSocket activeSocket;

    private volatile boolean running;

    private volatile List<MarketSubscription> subscriptions = List.of();

    @Autowired
    public BitfinexMarketDataFeed(BitfinexKlineRestClient klineRestClient,
                                  CandleStorageService candleStorageService,
                                  MarketEventPublisher marketEventPublisher,
                                  MarketCollectorProperties properties,
                                  HttpClient httpClient,
                                  ObjectMapper objectMapper) {
        this.klineRestClient = klineRestClient;
        this.candleStorageService = candleStorageService;
        this.marketEventPublisher = marketEventPublisher;
        this.properties = properties;
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
    }

    @Override
    public BrokerCode brokerCode() {
        return BrokerCode.BITFINEX;
    }

    @Override
    public void start(List<MarketSubscription> configuredSubscriptions) {
        updateSubscriptions(configuredSubscriptions);
    }

    @Override
    public void updateSubscriptions(List<MarketSubscription> updatedSubscriptions) {
        stateLock.lock();
        try {
            updateSubscriptionsLocked(updatedSubscriptions);
        } finally {
            stateLock.unlock();
        }
    }

    @Override
    public void stop() {
        stateLock.lock();
        try {
            running = false;
            closeActiveSocket();
            clearChannelMappings();
            executor.close();
        } finally {
            stateLock.unlock();
        }
    }

    void processMessage(String text) {
        try {
            JsonNode message = objectMapper.readTree(text);
            if (message == null) {
                return;
            }
            if (message.isObject()) {
                handleEventMessage(message);
                return;
            }
            if (message.isArray()) {
                handleChannelMessage(message);
            }
        } catch (RuntimeException exception) {
            log.debug("Ignoring malformed Bitfinex WebSocket message", exception);
        }
    }

    private void updateSubscriptionsLocked(List<MarketSubscription> updatedSubscriptions) {
        List<MarketSubscription> nextSubscriptions = updatedSubscriptions == null
                ? List.of()
                : List.copyOf(updatedSubscriptions);
        List<MarketSubscription> previousSubscriptions = subscriptions;
        Set<InstrumentTimeframe> previousPairs = instrumentTimeframes(previousSubscriptions);
        List<MarketSubscription> additions = newlyAddedTimeframes(nextSubscriptions, previousPairs);
        Map<String, TopicSpec> previousTopics = buildTopicSpecs(previousSubscriptions);
        Map<String, TopicSpec> nextTopics = buildTopicSpecs(nextSubscriptions);

        subscriptions = nextSubscriptions;
        refreshLookupMaps(nextSubscriptions);
        pruneRemovedCandleStates(previousTopics.keySet(), nextTopics.keySet());

        if (nextSubscriptions.isEmpty()) {
            running = false;
            closeActiveSocket();
            clearChannelMappings();
            return;
        }

        running = true;
        if (!additions.isEmpty()) {
            executor.execute(() -> backfill(additions));
        }

        WebSocket socket = activeSocket;
        if (socket != null && !socket.isOutputClosed()) {
            sendSubscribeDiff(socket, previousTopics, nextTopics);
            sendUnsubscribeDiff(socket, previousTopics, nextTopics);
        }
        ensureConnected();
    }

    private void refreshLookupMaps(List<MarketSubscription> nextSubscriptions) {
        tradeSubscriptionsByTradingSymbol.clear();
        candleSubscriptionsByKey.clear();
        for (MarketSubscription subscription : nextSubscriptions) {
            String tradingSymbol = BitfinexSymbolNormalizer.toTradingSymbol(subscription.symbol());
            tradeSubscriptionsByTradingSymbol.put(tradingSymbol, subscription);
            if (subscription.timeframes() == null) {
                continue;
            }
            for (TimeframeCode timeframeCode : subscription.timeframes()) {
                Optional<String> mappedTf = BitfinexTimeframeMapper.map(timeframeCode);
                if (mappedTf.isEmpty()) {
                    log.warn("Skipping unsupported Bitfinex timeframe {} for symbol {}",
                            timeframeCode, subscription.symbol());
                    continue;
                }
                String candleKey = candleKey(mappedTf.get(), tradingSymbol);
                candleSubscriptionsByKey.put(candleKey, new CandleChannelTarget(subscription, timeframeCode));
            }
        }
    }

    private void pruneRemovedCandleStates(Set<String> previousTopicKeys, Set<String> nextTopicKeys) {
        for (String topicKey : previousTopicKeys) {
            if (!nextTopicKeys.contains(topicKey) && topicKey.startsWith(BitfinexConstants.CHANNEL_CANDLES + ":")) {
                String candleKey = topicKey.substring((BitfinexConstants.CHANNEL_CANDLES + ":").length());
                currentCandlesByKey.remove(candleKey);
            }
        }
    }

    private Map<String, TopicSpec> buildTopicSpecs(List<MarketSubscription> configuredSubscriptions) {
        Map<String, TopicSpec> topics = new LinkedHashMap<>();
        for (MarketSubscription subscription : configuredSubscriptions) {
            String tradingSymbol = BitfinexSymbolNormalizer.toTradingSymbol(subscription.symbol());
            String tradeTopicKey = bindingKey(BitfinexConstants.CHANNEL_TRADES, tradingSymbol);
            topics.put(tradeTopicKey, TopicSpec.trades(tradingSymbol));
            if (subscription.timeframes() == null) {
                continue;
            }
            for (TimeframeCode timeframeCode : subscription.timeframes()) {
                Optional<String> mappedTf = BitfinexTimeframeMapper.map(timeframeCode);
                if (mappedTf.isEmpty()) {
                    continue;
                }
                String candleKey = candleKey(mappedTf.get(), tradingSymbol);
                String candleTopicKey = bindingKey(BitfinexConstants.CHANNEL_CANDLES, candleKey);
                topics.put(candleTopicKey, TopicSpec.candles(candleKey));
            }
        }
        return topics;
    }

    private void sendSubscribeDiff(WebSocket socket,
                                   Map<String, TopicSpec> previousTopics,
                                   Map<String, TopicSpec> nextTopics) {
        for (Map.Entry<String, TopicSpec> entry : nextTopics.entrySet()) {
            if (!previousTopics.containsKey(entry.getKey())) {
                sendSubscribe(socket, entry.getValue());
            }
        }
    }

    private void sendUnsubscribeDiff(WebSocket socket,
                                     Map<String, TopicSpec> previousTopics,
                                     Map<String, TopicSpec> nextTopics) {
        for (String topicKey : previousTopics.keySet()) {
            if (nextTopics.containsKey(topicKey)) {
                continue;
            }
            Integer chanId = channelKeyToChanId.remove(topicKey);
            if (chanId != null) {
                chanIdToChannel.remove(chanId);
                sendUnsubscribe(socket, chanId);
            }
        }
    }

    private void sendAllSubscriptions(WebSocket socket) {
        for (TopicSpec spec : buildTopicSpecs(subscriptions).values()) {
            sendSubscribe(socket, spec);
        }
    }

    private void sendSubscribe(WebSocket socket, TopicSpec spec) {
        ObjectNode request = objectMapper.createObjectNode();
        request.put(BitfinexConstants.EVENT_KEY, BitfinexConstants.EVENT_SUBSCRIBE);
        request.put(BitfinexConstants.CHANNEL_KEY, spec.channel());
        if (BitfinexConstants.CHANNEL_TRADES.equals(spec.channel())) {
            request.put(BitfinexConstants.SYMBOL_KEY, spec.target());
        } else {
            request.put(BitfinexConstants.KEY_FIELD, spec.target());
        }
        socket.sendText(request.toString(), true);
    }

    private void sendUnsubscribe(WebSocket socket, int chanId) {
        ObjectNode request = objectMapper.createObjectNode();
        request.put(BitfinexConstants.EVENT_KEY, BitfinexConstants.EVENT_UNSUBSCRIBE);
        request.put(BitfinexConstants.CHAN_ID_KEY, chanId);
        socket.sendText(request.toString(), true);
    }

    private void handleEventMessage(JsonNode message) {
        String event = textValue(message.get(BitfinexConstants.EVENT_KEY));
        if (event == null || BitfinexConstants.EVENT_INFO.equals(event) || BitfinexConstants.EVENT_PONG.equals(event)) {
            return;
        }
        if (BitfinexConstants.EVENT_SUBSCRIBED.equals(event)) {
            handleSubscribedEvent(message);
            return;
        }
        if (BitfinexConstants.EVENT_UNSUBSCRIBED.equals(event)) {
            handleUnsubscribedEvent(message);
        }
    }

    private void handleSubscribedEvent(JsonNode message) {
        JsonNode chanIdNode = message.get(BitfinexConstants.CHAN_ID_KEY);
        String channel = textValue(message.get(BitfinexConstants.CHANNEL_KEY));
        if (chanIdNode == null || !chanIdNode.isNumber() || channel == null) {
            return;
        }
        int chanId = chanIdNode.asInt();
        String target = BitfinexConstants.CHANNEL_TRADES.equals(channel)
                ? textValue(message.get(BitfinexConstants.SYMBOL_KEY))
                : textValue(message.get(BitfinexConstants.KEY_FIELD));
        if (target == null) {
            return;
        }
        String key = bindingKey(channel, target);
        chanIdToChannel.put(chanId, new ChannelBinding(channel, target));
        channelKeyToChanId.put(key, chanId);
    }

    private void handleUnsubscribedEvent(JsonNode message) {
        JsonNode chanIdNode = message.get(BitfinexConstants.CHAN_ID_KEY);
        if (chanIdNode == null || !chanIdNode.isNumber()) {
            return;
        }
        int chanId = chanIdNode.asInt();
        ChannelBinding removed = chanIdToChannel.remove(chanId);
        if (removed != null) {
            channelKeyToChanId.remove(bindingKey(removed.channel(), removed.target()));
        }
    }

    private void handleChannelMessage(JsonNode message) {
        if (message.size() < 2 || !message.get(0).isNumber()) {
            return;
        }
        int chanId = message.get(0).asInt();
        JsonNode second = message.get(1);
        if (second != null && second.isString() && BitfinexConstants.MESSAGE_HEARTBEAT.equals(second.asString())) {
            return;
        }
        ChannelBinding binding = chanIdToChannel.get(chanId);
        if (binding == null) {
            return;
        }
        if (BitfinexConstants.CHANNEL_TRADES.equals(binding.channel())) {
            handleTradeMessage(binding.target(), message);
            return;
        }
        if (BitfinexConstants.CHANNEL_CANDLES.equals(binding.channel())) {
            handleCandleMessage(binding.target(), second);
        }
    }

    private void handleTradeMessage(String tradingSymbol, JsonNode message) {
        if (message.size() < 3) {
            return;
        }
        String updateType = textValue(message.get(1));
        if (!BitfinexConstants.MESSAGE_TRADE_EXECUTED.equals(updateType)) {
            return;
        }
        JsonNode payload = message.get(2);
        if (payload == null || !payload.isArray() || payload.size() < 4) {
            return;
        }
        MarketSubscription subscription = tradeSubscriptionsByTradingSymbol.get(tradingSymbol);
        if (subscription == null) {
            return;
        }
        BigDecimal price = toDecimal(payload.get(TRADE_PRICE_INDEX));
        if (price == null || price.signum() <= 0) {
            return;
        }
        Instant timestamp = Instant.ofEpochMilli(payload.get(TRADE_MTS_INDEX).asLong());
        marketEventPublisher.publish(new TickEvent(
                subscription.instrumentPairId(),
                subscription.symbol(),
                price,
                null,
                null,
                timestamp
        ));
    }

    private void handleCandleMessage(String candleKey, JsonNode payload) {
        CandleChannelTarget target = candleSubscriptionsByKey.get(candleKey);
        if (target == null || payload == null || !payload.isArray() || payload.isEmpty()) {
            return;
        }
        if (payload.get(0).isArray()) {
            handleCandleSnapshot(candleKey, target, payload);
            return;
        }
        handleCandleUpdate(candleKey, target, payload);
    }

    private void handleCandleSnapshot(String candleKey, CandleChannelTarget target, JsonNode snapshot) {
        Instant now = Instant.now();
        List<CandleEvent> candles = new ArrayList<>();
        for (JsonNode row : snapshot) {
            CandleEvent parsed = parseCandleRow(target.subscription(), target.timeframeCode(), row, now);
            if (parsed != null) {
                candles.add(parsed);
            }
        }
        if (candles.isEmpty()) {
            return;
        }
        candles.sort(Comparator.comparing(CandleEvent::openTime));
        for (int i = 0; i < candles.size() - 1; i++) {
            CandleEvent candle = candles.get(i);
            candleStorageService.upsertCandle(candle);
        }
        CandleEvent latest = candles.getLast();
        if (latest.closed()) {
            candleStorageService.upsertCandle(latest);
        }
        currentCandlesByKey.put(candleKey, latest);
    }

    private void handleCandleUpdate(String candleKey, CandleChannelTarget target, JsonNode row) {
        CandleEvent incoming = parseCandleRow(target.subscription(), target.timeframeCode(), row, Instant.now());
        if (incoming == null) {
            return;
        }
        CandleEvent previous = currentCandlesByKey.get(candleKey);
        if (previous != null && incoming.openTime().isAfter(previous.openTime())) {
            CandleEvent closedPrevious = new CandleEvent(
                    previous.instrumentPairId(),
                    previous.symbol(),
                    previous.timeframeCode(),
                    previous.openTime(),
                    previous.closeTime(),
                    previous.open(),
                    previous.high(),
                    previous.low(),
                    previous.close(),
                    previous.volume(),
                    true
            );
            candleStorageService.upsertCandle(closedPrevious);
            marketEventPublisher.publish(closedPrevious);
            currentCandlesByKey.put(candleKey, incoming);
            return;
        }
        if (previous == null || incoming.openTime().equals(previous.openTime())) {
            currentCandlesByKey.put(candleKey, incoming);
        }
    }

    private CandleEvent parseCandleRow(MarketSubscription subscription,
                                       TimeframeCode timeframeCode,
                                       JsonNode row,
                                       Instant now) {
        if (row == null || !row.isArray() || row.size() < 6) {
            return null;
        }
        Instant openTime = Instant.ofEpochMilli(row.get(CANDLE_MTS_INDEX).asLong());
        BigDecimal open = toDecimal(row.get(CANDLE_OPEN_INDEX));
        BigDecimal close = toDecimal(row.get(CANDLE_CLOSE_INDEX));
        BigDecimal high = toDecimal(row.get(CANDLE_HIGH_INDEX));
        BigDecimal low = toDecimal(row.get(CANDLE_LOW_INDEX));
        BigDecimal volume = toDecimal(row.get(CANDLE_VOLUME_INDEX));
        if (open == null || close == null || high == null || low == null || volume == null) {
            return null;
        }
        Instant closeTime = openTime.plus(TimeframeDurations.duration(timeframeCode));
        boolean closed = !closeTime.isAfter(now);
        return new CandleEvent(
                subscription.instrumentPairId(),
                subscription.symbol(),
                timeframeCode,
                openTime,
                closeTime,
                open,
                high,
                low,
                close,
                volume,
                closed
        );
    }

    private void ensureConnected() {
        if (!connecting.compareAndSet(false, true)) {
            return;
        }
        executor.execute(() -> {
            try {
                connectWithReconnect();
            } finally {
                connecting.set(false);
            }
        });
    }

    private void connectWithReconnect() {
        long initialDelayMillis = properties.getReconnectInitialDelayMillis();
        long maxBackoffMillis = properties.getReconnectMaxDelayMillis();
        AtomicLong backoffMillis = new AtomicLong(initialDelayMillis);
        AtomicBoolean initialConnect = new AtomicBoolean(true);

        while (running) {
            CountDownLatch disconnected = new CountDownLatch(1);
            AtomicBoolean connected = new AtomicBoolean(false);
            BitfinexWebSocketListener listener = new BitfinexWebSocketListener(
                    disconnected, connected, backoffMillis, initialConnect);
            URI uri = URI.create(properties.getBitfinexWebSocketBaseUrl());
            try {
                WebSocket socket = httpClient.newWebSocketBuilder()
                        .buildAsync(uri, listener)
                        .join();
                activeSocket = socket;
                executor.execute(() -> heartbeat(socket, connected));
                disconnected.await();
                clearSocketReference(socket);
                connected.set(false);
                if (!running) {
                    return;
                }
                Thread.sleep(backoffMillis.get());
                backoffMillis.set(Math.min(backoffMillis.get() * 2, maxBackoffMillis));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException exception) {
                log.warn("Bitfinex public WebSocket connection failed: {}", exception.getMessage());
                if (!running) {
                    return;
                }
                try {
                    Thread.sleep(backoffMillis.get());
                } catch (InterruptedException interruptedException) {
                    Thread.currentThread().interrupt();
                    return;
                }
                backoffMillis.set(Math.min(backoffMillis.get() * 2, maxBackoffMillis));
            }
        }
    }

    private void clearSocketReference(WebSocket socket) {
        if (activeSocket == socket) {
            activeSocket = null;
        }
    }

    private void closeActiveSocket() {
        WebSocket socket = activeSocket;
        activeSocket = null;
        if (socket != null) {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, BitfinexConstants.WEBSOCKET_SHUTDOWN_REASON);
        }
    }

    private void clearChannelMappings() {
        chanIdToChannel.clear();
        channelKeyToChanId.clear();
        currentCandlesByKey.clear();
    }

    private void heartbeat(WebSocket socket, AtomicBoolean connected) {
        int intervalSeconds = properties.getHeartbeatIntervalSeconds();
        while (running && connected.get()) {
            try {
                Thread.sleep(Duration.ofSeconds(intervalSeconds).toMillis());
                if (running && connected.get()) {
                    ObjectNode ping = objectMapper.createObjectNode();
                    ping.put(BitfinexConstants.EVENT_KEY, BitfinexConstants.EVENT_PING);
                    ping.put(BitfinexConstants.CID_KEY, pingSequence.incrementAndGet());
                    socket.sendText(ping.toString(), true);
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException exception) {
                log.debug("Bitfinex heartbeat send failed", exception);
                return;
            }
        }
    }

    private void backfill(List<MarketSubscription> configuredSubscriptions) {
        int limit = properties.getBackfillLimit();
        for (MarketSubscription subscription : configuredSubscriptions) {
            if (subscription.timeframes() == null) {
                continue;
            }
            for (TimeframeCode timeframeCode : subscription.timeframes()) {
                try {
                    for (CandleEvent candle : klineRestClient.fetchHistoricalKlines(
                            subscription.instrumentPairId(),
                            subscription.symbol(),
                            timeframeCode,
                            limit)) {
                        candleStorageService.upsertCandle(candle);
                    }
                } catch (RuntimeException exception) {
                    log.warn("Bitfinex historical candle backfill failed for {} {}",
                            subscription.symbol(), timeframeCode, exception);
                }
            }
        }
    }

    private void backfillOnReconnect() {
        for (MarketSubscription subscription : subscriptions) {
            if (subscription.timeframes() == null) {
                continue;
            }
            for (TimeframeCode timeframeCode : subscription.timeframes()) {
                try {
                    for (CandleEvent candle : klineRestClient.fetchHistoricalKlines(
                            subscription.instrumentPairId(),
                            subscription.symbol(),
                            timeframeCode,
                            RECONNECT_BACKFILL_LIMIT)) {
                        candleStorageService.upsertCandle(candle);
                        if (candle.closed()) {
                            marketEventPublisher.publish(candle);
                        }
                    }
                } catch (RuntimeException exception) {
                    log.warn("Bitfinex reconnect backfill failed for {} {}: {}",
                            subscription.symbol(), timeframeCode, exception.getMessage());
                }
            }
        }
    }

    private List<MarketSubscription> newlyAddedTimeframes(List<MarketSubscription> updatedSubscriptions,
                                                          Set<InstrumentTimeframe> previousPairs) {
        List<MarketSubscription> additions = new ArrayList<>();
        Set<InstrumentTimeframe> scheduledPairs = new HashSet<>(previousPairs);
        for (MarketSubscription subscription : updatedSubscriptions) {
            if (subscription.timeframes() == null) {
                continue;
            }
            List<TimeframeCode> newTimeframes = subscription.timeframes().stream()
                    .filter(timeframe -> BitfinexTimeframeMapper.map(timeframe).isPresent())
                    .filter(timeframe -> scheduledPairs.add(
                            new InstrumentTimeframe(subscription.instrumentPairId(), timeframe)))
                    .toList();
            if (!newTimeframes.isEmpty()) {
                additions.add(new MarketSubscription(
                        subscription.instrumentPairId(),
                        subscription.brokerCode(),
                        subscription.symbol(),
                        subscription.marketCategory(),
                        newTimeframes
                ));
            }
        }
        return additions;
    }

    private Set<InstrumentTimeframe> instrumentTimeframes(List<MarketSubscription> configuredSubscriptions) {
        return configuredSubscriptions.stream()
                .filter(subscription -> subscription.timeframes() != null)
                .flatMap(subscription -> subscription.timeframes().stream()
                        .map(timeframe -> new InstrumentTimeframe(subscription.instrumentPairId(), timeframe)))
                .collect(Collectors.toSet());
    }

    private static String candleKey(String mappedTimeframe, String tradingSymbol) {
        return BitfinexConstants.CANDLE_KEY_PREFIX
                + mappedTimeframe
                + BitfinexConstants.KEY_DELIMITER
                + tradingSymbol;
    }

    private static String bindingKey(String channel, String target) {
        return channel + BitfinexConstants.KEY_DELIMITER + target;
    }

    private static BigDecimal toDecimal(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        try {
            if (node.isNumber()) {
                return node.decimalValue();
            }
            String text = node.asString();
            return text == null || text.isBlank() ? null : new BigDecimal(text.trim());
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static String textValue(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull() || !node.isString()) {
            return null;
        }
        return node.asString();
    }

    private final class BitfinexWebSocketListener implements WebSocket.Listener {

        private final CountDownLatch disconnected;

        private final AtomicBoolean connected;

        private final AtomicLong backoffMillis;

        private final AtomicBoolean initialConnect;

        private final StringBuilder frameBuffer = new StringBuilder();

        private BitfinexWebSocketListener(CountDownLatch disconnected,
                                          AtomicBoolean connected,
                                          AtomicLong backoffMillis,
                                          AtomicBoolean initialConnect) {
            this.disconnected = disconnected;
            this.connected = connected;
            this.backoffMillis = backoffMillis;
            this.initialConnect = initialConnect;
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            connected.set(true);
            backoffMillis.set(properties.getReconnectInitialDelayMillis());
            clearChannelMappings();
            webSocket.request(Long.MAX_VALUE);
            sendAllSubscriptions(webSocket);
            if (!initialConnect.getAndSet(false)) {
                log.info("Bitfinex public WebSocket reconnected, running gap recovery");
                executor.execute(BitfinexMarketDataFeed.this::backfillOnReconnect);
            }
        }

        @Override
        public CompletableFuture<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            webSocket.request(Long.MAX_VALUE);
            frameBuffer.append(data);
            if (last) {
                processMessage(frameBuffer.toString());
                frameBuffer.setLength(0);
            }
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            connected.set(false);
            disconnected.countDown();
            if (!running) {
                return;
            }
            if (error instanceof IOException) {
                log.warn("Bitfinex public WebSocket disconnected ({}), reconnecting...", error.getMessage());
            } else {
                log.warn("Bitfinex public WebSocket error", error);
            }
        }

        @Override
        public CompletableFuture<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            connected.set(false);
            disconnected.countDown();
            return CompletableFuture.completedFuture(null);
        }
    }

    private record InstrumentTimeframe(long instrumentPairId, TimeframeCode timeframeCode) {
    }

    private record CandleChannelTarget(MarketSubscription subscription, TimeframeCode timeframeCode) {
    }

    private record ChannelBinding(String channel, String target) {
    }

    private record TopicSpec(String channel, String target) {

        static TopicSpec trades(String tradingSymbol) {
            return new TopicSpec(BitfinexConstants.CHANNEL_TRADES, tradingSymbol);
        }

        static TopicSpec candles(String candleKey) {
            return new TopicSpec(BitfinexConstants.CHANNEL_CANDLES, candleKey);
        }
    }
}
