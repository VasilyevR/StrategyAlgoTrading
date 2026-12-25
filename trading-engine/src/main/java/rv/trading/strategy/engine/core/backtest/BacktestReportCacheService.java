package rv.trading.strategy.engine.core.backtest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.engine.config.BacktestCacheProperties;
import rv.trading.strategy.engine.config.TradingEngineProperties;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class BacktestReportCacheService {

    private final TradingEngineProperties properties;

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    private final JsonMapper jsonMapper;

    public Optional<BacktestReport> findCachedReport(String cacheKey) {
        StringRedisTemplate redisTemplate = resolveActiveRedisTemplate();
        if (redisTemplate == null) {
            return Optional.empty();
        }
        try {
            String payload = redisTemplate.opsForValue().get(cacheKey);
            if (payload == null || payload.isBlank()) {
                return Optional.empty();
            }
            BacktestReport cachedReport = jsonMapper.readValue(payload, BacktestReport.class);
            return Optional.of(markCached(cachedReport));
        } catch (JacksonException exception) {
            log.warn("Failed to deserialize cached backtest report for key={}: {}", cacheKey, exception.getMessage());
            return Optional.empty();
        } catch (RuntimeException exception) {
            log.warn("Redis read failed for backtest report key={}: {}", cacheKey, exception.getMessage());
            return Optional.empty();
        }
    }

    public void storeReport(String cacheKey, BacktestReport report) {
        StringRedisTemplate redisTemplate = resolveActiveRedisTemplate();
        if (redisTemplate == null) {
            return;
        }
        BacktestCacheProperties cacheProperties = properties.getBacktestCache();
        Duration ttl = Duration.ofMinutes(cacheProperties.getTtlMinutes());
        try {
            String payload = jsonMapper.writeValueAsString(report);
            redisTemplate.opsForValue().set(cacheKey, payload, ttl);
        } catch (JacksonException exception) {
            log.warn("Failed to serialize backtest report for key={}: {}", cacheKey, exception.getMessage());
        } catch (RuntimeException exception) {
            log.warn("Redis write failed for backtest report key={}: {}", cacheKey, exception.getMessage());
        }
    }

    public String buildCacheKey(BacktestRequest request, AlgotradingRuntimeConfig config) {
        String serializedConfig = serializeQuietly(config);
        String rawKey = request.algotradingId()
                + BacktestConstants.CACHE_KEY_DELIMITER
                + request.from().getEpochSecond()
                + BacktestConstants.CACHE_KEY_DELIMITER
                + request.to().getEpochSecond()
                + BacktestConstants.CACHE_KEY_DELIMITER
                + request.initialBalance().stripTrailingZeros().toPlainString()
                + BacktestConstants.CACHE_KEY_DELIMITER
                + request.feeRatePercent().stripTrailingZeros().toPlainString()
                + BacktestConstants.CACHE_KEY_DELIMITER
                + request.slippagePercent().stripTrailingZeros().toPlainString()
                + BacktestConstants.CACHE_KEY_DELIMITER
                + request.tickMode().name()
                + BacktestConstants.CACHE_KEY_DELIMITER
                + serializedConfig;
        return BacktestConstants.CACHE_KEY_PREFIX
                + request.algotradingId()
                + BacktestConstants.CACHE_KEY_DELIMITER
                + sha256Hex(rawKey);
    }

    private StringRedisTemplate resolveActiveRedisTemplate() {
        BacktestCacheProperties cacheProperties = properties.getBacktestCache();
        if (cacheProperties == null || !cacheProperties.isEnabled()) {
            return null;
        }
        return redisTemplateProvider.getIfAvailable();
    }

    private String serializeQuietly(AlgotradingRuntimeConfig config) {
        try {
            return jsonMapper.writeValueAsString(config);
        } catch (JacksonException exception) {
            log.warn("Failed to serialize runtime config for cache key: {}", exception.getMessage());
            return config.toString();
        }
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", exception);
        }
    }

    private static BacktestReport markCached(BacktestReport report) {
        return new BacktestReport(
                report.algotradingId(),
                report.brokerCode(),
                report.symbol(),
                report.from(),
                report.to(),
                report.initialBalance(),
                report.finalBalance(),
                report.netPnl(),
                report.returnPercent(),
                report.totalCommission(),
                report.feeShareOfGrossPercent(),
                report.totalTrades(),
                report.winningTrades(),
                report.losingTrades(),
                report.winRatePercent(),
                report.profitFactor(),
                report.maxDrawdownPercent(),
                report.orchestratorSwitchCount(),
                report.timeframeSummaries(),
                report.orchestratorSwitches(),
                report.trades(),
                true
        );
    }
}
