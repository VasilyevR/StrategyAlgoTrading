package rv.trading.strategy.engine.core.backtest;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.contracts.enums.BacktestTickMode;
import rv.trading.strategy.engine.config.BacktestCacheProperties;
import rv.trading.strategy.engine.config.TradingEngineProperties;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class BacktestReportCacheServiceTest {

    private static final String CACHE_KEY = "bt:report:abc123";

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().findAndAddModules().build();

    @Mock
    private ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private TradingEngineProperties properties;

    private BacktestReportCacheService cacheService;

    @BeforeEach
    void setUp() {
        properties = new TradingEngineProperties();
        BacktestCacheProperties cacheProperties = new BacktestCacheProperties();
        cacheProperties.setEnabled(true);
        cacheProperties.setTtlMinutes(30);
        properties.setBacktestCache(cacheProperties);
        cacheService = new BacktestReportCacheService(properties, redisTemplateProvider, JSON_MAPPER);
    }

    @Test
    void returnsCachedReportMarkedAsCachedOnHit() {
        BacktestReport report = Instancio.of(BacktestReport.class)
                .set(Select.field(BacktestReport.class, "cached"), false)
                .set(Select.field(BacktestReport.class, "trades"), List.of())
                .set(Select.field(BacktestReport.class, "timeframeSummaries"), List.of())
                .set(Select.field(BacktestReport.class, "orchestratorSwitches"), List.of())
                .create();
        given(redisTemplateProvider.getIfAvailable()).willReturn(redisTemplate);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get(CACHE_KEY)).willReturn(JSON_MAPPER.writeValueAsString(report));

        Optional<BacktestReport> result = cacheService.findCachedReport(CACHE_KEY);

        assertThat(result).isPresent();
        assertThat(result.get().cached()).isTrue();
        assertThat(result.get().algotradingId()).isEqualTo(report.algotradingId());
        assertThat(result.get().symbol()).isEqualTo(report.symbol());
    }

    @Test
    void storesReportWithConfiguredTtl() {
        BacktestReport report = Instancio.of(BacktestReport.class)
                .set(Select.field(BacktestReport.class, "cached"), false)
                .set(Select.field(BacktestReport.class, "trades"), List.of())
                .set(Select.field(BacktestReport.class, "timeframeSummaries"), List.of())
                .set(Select.field(BacktestReport.class, "orchestratorSwitches"), List.of())
                .create();
        given(redisTemplateProvider.getIfAvailable()).willReturn(redisTemplate);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);

        cacheService.storeReport(CACHE_KEY, report);

        verify(valueOperations).set(CACHE_KEY, JSON_MAPPER.writeValueAsString(report), Duration.ofMinutes(30));
    }

    @Test
    void skipsRedisWhenCacheDisabled() {
        properties.getBacktestCache().setEnabled(false);

        Optional<BacktestReport> result = cacheService.findCachedReport(CACHE_KEY);

        assertThat(result).isEmpty();
        verifyNoInteractions(redisTemplateProvider);
    }

    @Test
    void returnsEmptyWhenRedisReadThrowsException() {
        given(redisTemplateProvider.getIfAvailable()).willReturn(redisTemplate);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get(anyString())).willThrow(new IllegalStateException("Redis unavailable"));

        Optional<BacktestReport> result = cacheService.findCachedReport(CACHE_KEY);

        assertThat(result).isEmpty();
    }

    @Test
    void buildsCacheKeyWithAlgotradingIdPrefixBeforeSha256Hash() {
        BacktestRequest request = new BacktestRequest(
                42L,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-02T00:00:00Z"),
                new BigDecimal("1000"),
                new BigDecimal("0.1"),
                new BigDecimal("0.05"),
                BacktestTickMode.OHLC_4_TICKS
        );
        AlgotradingRuntimeConfig config = Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "algotradingId"), 42L)
                .create();

        String key = cacheService.buildCacheKey(request, config);

        assertThat(key).startsWith("bt:report:42:");
        assertThat(key.substring("bt:report:42:".length())).hasSize(64);
    }
}
