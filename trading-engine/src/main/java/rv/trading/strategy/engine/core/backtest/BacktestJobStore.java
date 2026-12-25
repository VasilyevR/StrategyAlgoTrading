package rv.trading.strategy.engine.core.backtest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import rv.trading.strategy.contracts.dto.internal.BacktestJobView;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
@RequiredArgsConstructor
public class BacktestJobStore {

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    private final JsonMapper jsonMapper;

    private final ConcurrentHashMap<String, BacktestJobView> fallbackStore = new ConcurrentHashMap<>();

    public void save(BacktestJobView job) {
        if (job == null || job.jobId() == null || job.jobId().isBlank()) {
            return;
        }
        evictExpiredFallbackEntries(Instant.now());
        fallbackStore.put(job.jobId(), job);

        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate == null) {
            return;
        }
        String key = BacktestConstants.JOB_CACHE_KEY_PREFIX + job.jobId();
        Duration ttl = Duration.ofMinutes(BacktestConstants.JOB_TTL_MINUTES);
        try {
            String payload = jsonMapper.writeValueAsString(job);
            redisTemplate.opsForValue().set(key, payload, ttl);
        } catch (JacksonException exception) {
            log.warn("Failed to serialize backtest job {}: {}", job.jobId(), exception.getMessage());
        } catch (RuntimeException exception) {
            log.warn("Redis write failed for backtest job {}: {}", job.jobId(), exception.getMessage());
        }
    }

    public Optional<BacktestJobView> findById(String jobId) {
        if (jobId == null || jobId.isBlank()) {
            return Optional.empty();
        }
        Optional<BacktestJobView> redisJob = readFromRedis(jobId);
        if (redisJob.isPresent()) {
            return redisJob;
        }
        BacktestJobView fallbackJob = fallbackStore.get(jobId);
        if (fallbackJob == null) {
            return Optional.empty();
        }
        if (isExpired(fallbackJob, Instant.now())) {
            fallbackStore.remove(jobId, fallbackJob);
            return Optional.empty();
        }
        return Optional.of(fallbackJob);
    }

    private Optional<BacktestJobView> readFromRedis(String jobId) {
        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate == null) {
            return Optional.empty();
        }
        String key = BacktestConstants.JOB_CACHE_KEY_PREFIX + jobId;
        try {
            String payload = redisTemplate.opsForValue().get(key);
            if (payload == null || payload.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(jsonMapper.readValue(payload, BacktestJobView.class));
        } catch (JacksonException exception) {
            log.warn("Failed to deserialize backtest job {}: {}", jobId, exception.getMessage());
            return Optional.empty();
        } catch (RuntimeException exception) {
            log.warn("Redis read failed for backtest job {}: {}", jobId, exception.getMessage());
            return Optional.empty();
        }
    }

    private void evictExpiredFallbackEntries(Instant now) {
        fallbackStore.entrySet().removeIf(entry -> isExpired(entry.getValue(), now));
    }

    private static boolean isExpired(BacktestJobView job, Instant now) {
        Instant reference = job.completedAt() != null ? job.completedAt() : job.createdAt();
        if (reference == null) {
            return false;
        }
        return Duration.between(reference, now).compareTo(Duration.ofMinutes(BacktestConstants.JOB_TTL_MINUTES)) > 0;
    }
}
