package rv.trading.strategy.collector.service;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import rv.trading.strategy.collector.config.BacktestCacheProperties;
import rv.trading.strategy.collector.config.MarketCollectorProperties;
import rv.trading.strategy.collector.feed.HistoricalCandleProvider;
import rv.trading.strategy.collector.feed.bitfinex.BitfinexConstants;
import rv.trading.strategy.collector.feed.bybit.BybitConstants;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class BacktestCandleHistoryServiceTest {

    private static final long INSTRUMENT_PAIR_ID = 77L;

    private static final long OTHER_INSTRUMENT_PAIR_ID = 99L;

    private static final String SYMBOL = "BTCUSDT";

    private static final Instant FROM = Instant.parse("2025-01-01T00:00:00Z");

    private static final Instant TO = Instant.parse("2025-01-02T00:00:00Z");

    private static final long TTL_MINUTES = 45L;

    private HistoricalCandleProvider bybitProvider;

    private HistoricalCandleProvider bitfinexProvider;

    private ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    private StringRedisTemplate redisTemplate;

    private ValueOperations<String, String> valueOperations;

    private MarketCollectorProperties properties;

    private JsonMapper jsonMapper;

    private BacktestCandleHistoryService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        bybitProvider = mock(HistoricalCandleProvider.class);
        bitfinexProvider = mock(HistoricalCandleProvider.class);
        given(bybitProvider.brokerCode()).willReturn(BrokerCode.BYBIT);
        given(bybitProvider.normalizeMarketCategory(null)).willReturn(BybitConstants.LINEAR_CATEGORY);
        given(bybitProvider.normalizeMarketCategory(BybitConstants.LINEAR_CATEGORY))
                .willReturn(BybitConstants.LINEAR_CATEGORY);
        given(bybitProvider.normalizeMarketCategory(BybitConstants.SPOT_CATEGORY))
                .willReturn(BybitConstants.SPOT_CATEGORY);

        given(bitfinexProvider.brokerCode()).willReturn(BrokerCode.BITFINEX);
        given(bitfinexProvider.normalizeMarketCategory(null)).willReturn(BitfinexConstants.DEFAULT_MARKET_CATEGORY);
        given(bitfinexProvider.normalizeMarketCategory(BybitConstants.LINEAR_CATEGORY))
                .willReturn(BitfinexConstants.DEFAULT_MARKET_CATEGORY);

        redisTemplateProvider = mock(ObjectProvider.class);
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);

        BacktestCacheProperties cacheProperties = new BacktestCacheProperties();
        cacheProperties.setEnabled(true);
        cacheProperties.setTtlMinutes(TTL_MINUTES);

        properties = new MarketCollectorProperties();
        properties.setBacktestCache(cacheProperties);

        jsonMapper = JsonMapper.builder().build();

        given(redisTemplateProvider.getIfAvailable()).willReturn(redisTemplate);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);

        service = new BacktestCandleHistoryService(
                List.of(bybitProvider, bitfinexProvider),
                properties,
                redisTemplateProvider,
                jsonMapper
        );
    }

    @Test
    void returnsCachedCandlesAndSkipsExchangeRestCallOnCacheHit() {
        CandleEvent candle = createCandle(FROM, INSTRUMENT_PAIR_ID);
        String expectedKey = BacktestCandleHistoryService.buildCacheKey(
                BrokerCode.BYBIT,
                SYMBOL,
                BybitConstants.LINEAR_CATEGORY,
                TimeframeCode.M15,
                FROM,
                TO
        );
        String serialized = jsonMapper.writeValueAsString(List.of(candle));
        given(valueOperations.get(expectedKey)).willReturn(serialized);

        List<CandleEvent> result = service.fetchHistoricalRange(
                BrokerCode.BYBIT,
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                BybitConstants.LINEAR_CATEGORY,
                TimeframeCode.M15,
                FROM,
                TO
        );

        assertThat(result).containsExactly(candle);
        verify(bybitProvider, never()).fetchHistoricalRange(
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                BybitConstants.LINEAR_CATEGORY,
                TimeframeCode.M15,
                FROM,
                TO
        );
        verify(bitfinexProvider, never()).fetchHistoricalRange(
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                BybitConstants.LINEAR_CATEGORY,
                TimeframeCode.M15,
                FROM,
                TO
        );
    }

    @Test
    void restampsInstrumentPairIdWhenCachedEntryHasDifferentId() {
        CandleEvent cachedCandle = createCandle(FROM, OTHER_INSTRUMENT_PAIR_ID);
        String expectedKey = BacktestCandleHistoryService.buildCacheKey(
                BrokerCode.BYBIT,
                SYMBOL,
                BybitConstants.LINEAR_CATEGORY,
                TimeframeCode.M15,
                FROM,
                TO
        );
        String serialized = jsonMapper.writeValueAsString(List.of(cachedCandle));
        given(valueOperations.get(expectedKey)).willReturn(serialized);

        List<CandleEvent> result = service.fetchHistoricalRange(
                BrokerCode.BYBIT,
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                BybitConstants.LINEAR_CATEGORY,
                TimeframeCode.M15,
                FROM,
                TO
        );

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().instrumentPairId()).isEqualTo(INSTRUMENT_PAIR_ID);
        assertThat(result.getFirst().openTime()).isEqualTo(cachedCandle.openTime());
        assertThat(result.getFirst().close()).isEqualByComparingTo(cachedCandle.close());
    }

    @Test
    void fetchesFromExchangeAndStoresWithConfiguredTtlOnCacheMiss() {
        CandleEvent candle = createCandle(FROM, INSTRUMENT_PAIR_ID);
        String expectedKey = BacktestCandleHistoryService.buildCacheKey(
                BrokerCode.BITFINEX,
                SYMBOL,
                BitfinexConstants.DEFAULT_MARKET_CATEGORY,
                TimeframeCode.H1,
                FROM,
                TO
        );
        List<CandleEvent> fetched = List.of(candle);
        given(valueOperations.get(expectedKey)).willReturn(null);
        given(bitfinexProvider.fetchHistoricalRange(
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                BitfinexConstants.DEFAULT_MARKET_CATEGORY,
                TimeframeCode.H1,
                FROM,
                TO
        )).willReturn(fetched);

        List<CandleEvent> result = service.fetchHistoricalRange(
                BrokerCode.BITFINEX,
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                null,
                TimeframeCode.H1,
                FROM,
                TO
        );

        assertThat(result).containsExactly(candle);
        String expectedPayload = jsonMapper.writeValueAsString(fetched);
        verify(valueOperations).set(expectedKey, expectedPayload, Duration.ofMinutes(TTL_MINUTES));
    }

    @Test
    void skipsCacheWriteWhenExchangeReturnsEmptyList() {
        String expectedKey = BacktestCandleHistoryService.buildCacheKey(
                BrokerCode.BYBIT,
                SYMBOL,
                BybitConstants.LINEAR_CATEGORY,
                TimeframeCode.M15,
                FROM,
                TO
        );
        given(valueOperations.get(expectedKey)).willReturn(null);
        given(bybitProvider.fetchHistoricalRange(
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                BybitConstants.LINEAR_CATEGORY,
                TimeframeCode.M15,
                FROM,
                TO
        )).willReturn(List.of());

        List<CandleEvent> result = service.fetchHistoricalRange(
                BrokerCode.BYBIT,
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                BybitConstants.LINEAR_CATEGORY,
                TimeframeCode.M15,
                FROM,
                TO
        );

        assertThat(result).isEmpty();
        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void fallsBackGracefullyToExchangeWhenRedisThrows() {
        CandleEvent candle = createCandle(FROM, INSTRUMENT_PAIR_ID);
        String expectedKey = BacktestCandleHistoryService.buildCacheKey(
                BrokerCode.BYBIT,
                SYMBOL,
                BybitConstants.SPOT_CATEGORY,
                TimeframeCode.M5,
                FROM,
                TO
        );
        List<CandleEvent> fetched = List.of(candle);
        String expectedPayload = jsonMapper.writeValueAsString(fetched);

        given(valueOperations.get(expectedKey)).willThrow(new RedisConnectionFailureException("Redis down"));
        given(bybitProvider.fetchHistoricalRange(
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                BybitConstants.SPOT_CATEGORY,
                TimeframeCode.M5,
                FROM,
                TO
        )).willReturn(fetched);
        doThrow(new RedisConnectionFailureException("Redis down"))
                .when(valueOperations)
                .set(expectedKey, expectedPayload, Duration.ofMinutes(TTL_MINUTES));

        List<CandleEvent> result = service.fetchHistoricalRange(
                BrokerCode.BYBIT,
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                BybitConstants.SPOT_CATEGORY,
                TimeframeCode.M5,
                FROM,
                TO
        );

        assertThat(result).containsExactly(candle);
    }

    @Test
    void rejectsUnsupportedBrokerCodeWithIllegalArgumentException() {
        assertThatThrownBy(() -> service.fetchHistoricalRange(
                BrokerCode.IBKR,
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                BybitConstants.LINEAR_CATEGORY,
                TimeframeCode.M15,
                FROM,
                TO
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unsupported broker code: IBKR");
    }

    private static CandleEvent createCandle(Instant openTime, long instrumentPairId) {
        return Instancio.of(CandleEvent.class)
                .set(Select.field(CandleEvent.class, "instrumentPairId"), instrumentPairId)
                .set(Select.field(CandleEvent.class, "symbol"), SYMBOL)
                .set(Select.field(CandleEvent.class, "timeframeCode"), TimeframeCode.M15)
                .set(Select.field(CandleEvent.class, "openTime"), openTime)
                .set(Select.field(CandleEvent.class, "closeTime"), openTime.plusSeconds(900))
                .set(Select.field(CandleEvent.class, "closed"), true)
                .create();
    }
}
