package rv.trading.strategy.collector.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import rv.trading.strategy.collector.config.BacktestCacheProperties;
import rv.trading.strategy.collector.config.MarketCollectorProperties;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;
import rv.trading.strategy.collector.feed.HistoricalCandleProvider;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class BacktestCandleHistoryService {

    public static final String CACHE_KEY_PREFIX = "bt:candles:";

    private static final String CACHE_KEY_DELIMITER = ":";

    private final Map<BrokerCode, HistoricalCandleProvider> providersByBroker;

    private final MarketCollectorProperties properties;

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    private final JsonMapper jsonMapper;

    public BacktestCandleHistoryService(
            List<HistoricalCandleProvider> historicalCandleProviders,
            MarketCollectorProperties properties,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            JsonMapper jsonMapper
    ) {
        this.providersByBroker = indexProviders(historicalCandleProviders);
        this.properties = properties;
        this.redisTemplateProvider = redisTemplateProvider;
        this.jsonMapper = jsonMapper;
    }

    private static Map<BrokerCode, HistoricalCandleProvider> indexProviders(List<HistoricalCandleProvider> providers) {
        Map<BrokerCode, HistoricalCandleProvider> indexed = new EnumMap<>(BrokerCode.class);
        for (HistoricalCandleProvider provider : providers) {
            indexed.put(provider.brokerCode(), provider);
        }
        return indexed;
    }

    public List<CandleEvent> fetchHistoricalRange(
            BrokerCode brokerCode,
            long instrumentPairId,
            String symbol,
            String marketCategory,
            TimeframeCode timeframeCode,
            Instant from,
            Instant to
    ) {
        HistoricalCandleProvider provider = resolveProvider(brokerCode);
        String resolvedCategory = provider.normalizeMarketCategory(marketCategory);
        String cacheKey = buildCacheKey(brokerCode, symbol, resolvedCategory, timeframeCode, from, to);

        List<CandleEvent> cached = readFromCache(cacheKey);
        if (cached != null) {
            return restampInstrumentPairId(cached, instrumentPairId);
        }

        List<CandleEvent> candles = provider.fetchHistoricalRange(
                instrumentPairId,
                symbol,
                resolvedCategory,
                timeframeCode,
                from,
                to
        );
        if (candles != null && !candles.isEmpty()) {
            writeToCache(cacheKey, candles);
        }
        return candles;
    }

    public static String buildCacheKey(
            BrokerCode brokerCode,
            String symbol,
            String marketCategory,
            TimeframeCode timeframeCode,
            Instant from,
            Instant to
    ) {
        return CACHE_KEY_PREFIX
                + brokerCode.name()
                + CACHE_KEY_DELIMITER
                + symbol
                + CACHE_KEY_DELIMITER
                + marketCategory
                + CACHE_KEY_DELIMITER
                + timeframeCode.name()
                + CACHE_KEY_DELIMITER
                + from.getEpochSecond()
                + CACHE_KEY_DELIMITER
                + to.getEpochSecond();
    }

    private HistoricalCandleProvider resolveProvider(BrokerCode brokerCode) {
        HistoricalCandleProvider provider = brokerCode == null ? null : providersByBroker.get(brokerCode);
        if (provider == null) {
            throw new IllegalArgumentException("Unsupported broker code: " + brokerCode);
        }
        return provider;
    }

    private static List<CandleEvent> restampInstrumentPairId(List<CandleEvent> candles, long instrumentPairId) {
        return candles.stream()
                .map(candle -> candle.instrumentPairId() == instrumentPairId
                        ? candle
                        : new CandleEvent(
                                instrumentPairId,
                                candle.symbol(),
                                candle.timeframeCode(),
                                candle.openTime(),
                                candle.closeTime(),
                                candle.open(),
                                candle.high(),
                                candle.low(),
                                candle.close(),
                                candle.volume(),
                                candle.closed()
                        ))
                .toList();
    }

    private List<CandleEvent> readFromCache(String cacheKey) {
        StringRedisTemplate redisTemplate = resolveActiveRedisTemplate();
        if (redisTemplate == null) {
            return null;
        }
        try {
            String payload = redisTemplate.opsForValue().get(cacheKey);
            if (payload == null || payload.isBlank()) {
                return null;
            }
            JavaType listType = jsonMapper.getTypeFactory().constructCollectionType(List.class, CandleEvent.class);
            return jsonMapper.readValue(payload, listType);
        } catch (JacksonException exception) {
            log.warn("Failed to deserialize cached backtest candles for key={}: {}", cacheKey, exception.getMessage());
            return null;
        } catch (RuntimeException exception) {
            log.warn("Redis read failed for backtest candles key={}: {}", cacheKey, exception.getMessage());
            return null;
        }
    }

    private void writeToCache(String cacheKey, List<CandleEvent> candles) {
        StringRedisTemplate redisTemplate = resolveActiveRedisTemplate();
        if (redisTemplate == null) {
            return;
        }
        BacktestCacheProperties cacheProperties = properties.getBacktestCache();
        Duration ttl = Duration.ofMinutes(cacheProperties.getTtlMinutes());
        try {
            String payload = jsonMapper.writeValueAsString(candles);
            redisTemplate.opsForValue().set(cacheKey, payload, ttl);
        } catch (JacksonException exception) {
            log.warn("Failed to serialize backtest candles for key={}: {}", cacheKey, exception.getMessage());
        } catch (RuntimeException exception) {
            log.warn("Redis write failed for backtest candles key={}: {}", cacheKey, exception.getMessage());
        }
    }

    private StringRedisTemplate resolveActiveRedisTemplate() {
        BacktestCacheProperties cacheProperties = properties.getBacktestCache();
        if (cacheProperties == null || !cacheProperties.isEnabled()) {
            return null;
        }
        return redisTemplateProvider.getIfAvailable();
    }
}
