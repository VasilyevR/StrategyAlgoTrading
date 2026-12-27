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
import rv.trading.strategy.contracts.dto.internal.BacktestJobView;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.enums.BacktestJobStatus;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class BacktestJobStoreTest {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().findAndAddModules().build();

    @Mock
    private ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private BacktestJobStore jobStore;

    @BeforeEach
    void setUp() {
        jobStore = new BacktestJobStore(redisTemplateProvider, JSON_MAPPER);
    }

    @Test
    void savesAndReadsJobFromRedisWithConfiguredTtl() {
        BacktestReport report = Instancio.of(BacktestReport.class)
                .set(Select.field(BacktestReport.class, "trades"), List.of())
                .set(Select.field(BacktestReport.class, "timeframeSummaries"), List.of())
                .set(Select.field(BacktestReport.class, "orchestratorSwitches"), List.of())
                .create();
        BacktestJobView job = new BacktestJobView(
                "job-redis-1",
                42L,
                BacktestJobStatus.COMPLETED,
                report,
                null,
                Instant.now(),
                Instant.now(),
                BacktestConstants.PROGRESS_PERCENT_COMPLETE,
                BacktestConstants.PROGRESS_STAGE_COMPLETED
        );
        String key = BacktestConstants.JOB_CACHE_KEY_PREFIX + job.jobId();
        String payload = JSON_MAPPER.writeValueAsString(job);
        given(redisTemplateProvider.getIfAvailable()).willReturn(redisTemplate);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get(key)).willReturn(payload);

        jobStore.save(job);
        Optional<BacktestJobView> found = jobStore.findById(job.jobId());

        verify(valueOperations).set(key, payload, Duration.ofMinutes(BacktestConstants.JOB_TTL_MINUTES));
        assertThat(found).isPresent();
        assertThat(found.get().jobId()).isEqualTo(job.jobId());
        assertThat(found.get().algotradingId()).isEqualTo(job.algotradingId());
        assertThat(found.get().status()).isEqualTo(BacktestJobStatus.COMPLETED);
        assertThat(found.get().progressPercent()).isEqualTo(job.progressPercent());
        assertThat(found.get().progressStage()).isEqualTo(job.progressStage());
    }

    @Test
    void fallsBackToInMemoryStoreWhenRedisIsDisabled() {
        BacktestJobView job = new BacktestJobView(
                "job-mem-1",
                17L,
                BacktestJobStatus.RUNNING,
                null,
                null,
                Instant.now(),
                null,
                BacktestConstants.PROGRESS_PERCENT_START,
                BacktestConstants.PROGRESS_STAGE_STARTING
        );
        given(redisTemplateProvider.getIfAvailable()).willReturn(null);

        jobStore.save(job);
        Optional<BacktestJobView> found = jobStore.findById(job.jobId());

        assertThat(found).contains(job);
    }

    @Test
    void fallsBackToInMemoryStoreWhenRedisThrows() {
        BacktestJobView job = new BacktestJobView(
                "job-fallback-1",
                23L,
                BacktestJobStatus.RUNNING,
                null,
                null,
                Instant.now(),
                null,
                BacktestConstants.PROGRESS_PERCENT_START,
                BacktestConstants.PROGRESS_STAGE_STARTING
        );
        String key = BacktestConstants.JOB_CACHE_KEY_PREFIX + job.jobId();
        given(redisTemplateProvider.getIfAvailable()).willReturn(redisTemplate);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get(key)).willThrow(new IllegalStateException("Redis unavailable"));

        jobStore.save(job);
        Optional<BacktestJobView> found = jobStore.findById(job.jobId());

        assertThat(found).contains(job);
    }

    @Test
    void returnsEmptyForBlankOrUnknownJobId() {
        given(redisTemplateProvider.getIfAvailable()).willReturn(null);

        assertThat(jobStore.findById(" ")).isEmpty();
        assertThat(jobStore.findById(null)).isEmpty();
        assertThat(jobStore.findById("missing-id")).isEmpty();
    }
}
