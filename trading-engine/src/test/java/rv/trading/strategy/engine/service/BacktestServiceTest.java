package rv.trading.strategy.engine.service;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.BacktestJobView;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.contracts.enums.BacktestJobStatus;
import rv.trading.strategy.contracts.enums.BacktestTickMode;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.engine.core.backtest.BacktestJobStore;
import rv.trading.strategy.engine.core.backtest.BacktestConstants;
import rv.trading.strategy.engine.core.backtest.BacktestProgressListener;
import rv.trading.strategy.engine.core.backtest.BacktestReportCacheService;
import rv.trading.strategy.engine.core.backtest.BacktestSimulationRunner;
import rv.trading.strategy.engine.core.port.credentials.BrokerCredentialsPort;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import rv.trading.strategy.engine.service.exception.ResourceNotFoundException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class BacktestServiceTest {

    private static final long ALGOTRADING_ID = 42L;

    private static final long BROKER_CLIENT_ID = 7L;

    private static final String CACHE_KEY = "bt:report:42:deadbeef";

    @Mock
    private RuntimeConfigPort runtimeConfigPort;

    @Mock
    private BrokerCredentialsPort brokerCredentialsPort;

    @Mock
    private BacktestSimulationRunner simulationRunner;

    @Mock
    private BacktestReportCacheService reportCacheService;

    @Mock
    private ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    private BacktestJobStore jobStore;

    private BacktestService backtestService;

    @BeforeEach
    void setUp() {
        jobStore = new BacktestJobStore(redisTemplateProvider, JsonMapper.builder().findAndAddModules().build());
        backtestService = new BacktestService(
                runtimeConfigPort,
                brokerCredentialsPort,
                simulationRunner,
                reportCacheService,
                jobStore
        );
    }

    @AfterEach
    void tearDown() {
        backtestService.shutdownExecutor();
    }

    @Test
    void returnsCachedReportWithoutRunningSimulationOnCacheHit() {
        BacktestRequest request = validRequest();
        AlgotradingRuntimeConfig config = runtimeConfig();
        DecryptedBrokerCredentials credentials = credentials();
        BacktestReport cachedReport = report(true);

        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.of(config));
        given(brokerCredentialsPort.loadCredentials(BROKER_CLIENT_ID)).willReturn(Optional.of(credentials));
        given(reportCacheService.buildCacheKey(request, config)).willReturn(CACHE_KEY);
        given(reportCacheService.findCachedReport(CACHE_KEY)).willReturn(Optional.of(cachedReport));

        BacktestReport result = backtestService.runBacktest(request);

        assertThat(result.cached()).isTrue();
        assertThat(result.algotradingId()).isEqualTo(cachedReport.algotradingId());
        verifyNoInteractions(simulationRunner);
    }

    @Test
    void runsSimulationAndStoresReportOnCacheMiss() {
        BacktestRequest request = validRequest();
        AlgotradingRuntimeConfig config = runtimeConfig();
        DecryptedBrokerCredentials credentials = credentials();
        BacktestReport freshReport = report(false);

        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.of(config));
        given(brokerCredentialsPort.loadCredentials(BROKER_CLIENT_ID)).willReturn(Optional.of(credentials));
        given(reportCacheService.buildCacheKey(request, config)).willReturn(CACHE_KEY);
        given(reportCacheService.findCachedReport(CACHE_KEY)).willReturn(Optional.empty());
        given(simulationRunner.run(request, config, BrokerCode.BYBIT, "linear")).willReturn(freshReport);

        BacktestReport result = backtestService.runBacktest(request);

        assertThat(result.cached()).isFalse();
        assertThat(result).isEqualTo(freshReport);
        verify(reportCacheService).storeReport(CACHE_KEY, freshReport);
    }

    @Test
    void throwsResourceNotFoundWhenAlgotradingConfigMissing() {
        BacktestRequest request = validRequest();
        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> backtestService.runBacktest(request))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(brokerCredentialsPort, simulationRunner, reportCacheService);
    }

    @Test
    void throwsResourceNotFoundWhenBrokerCredentialsMissing() {
        BacktestRequest request = validRequest();
        AlgotradingRuntimeConfig config = runtimeConfig();
        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.of(config));
        given(brokerCredentialsPort.loadCredentials(BROKER_CLIENT_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> backtestService.runBacktest(request))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(simulationRunner, reportCacheService);
    }

    @Test
    void throwsIllegalArgumentWhenRequestFieldsInvalid() {
        Instant from = Instant.parse("2026-01-10T00:00:00Z");
        Instant to = Instant.parse("2026-01-01T00:00:00Z");

        assertThatThrownBy(() -> backtestService.runBacktest(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                0L, to, from, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                ALGOTRADING_ID, from, to, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                ALGOTRADING_ID, to, to.plusSeconds(86400L * 181), BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                ALGOTRADING_ID, to, from, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                ALGOTRADING_ID, to, from, BigDecimal.TEN, new BigDecimal("-0.1"), BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                ALGOTRADING_ID, to, from, BigDecimal.TEN, BigDecimal.ZERO, new BigDecimal("-0.1"), BacktestTickMode.OHLC_4_TICKS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                ALGOTRADING_ID, to, from, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void enforcesPerTickModeMaxRangeDays() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        BacktestRequest minuteStreamTooLong = new BacktestRequest(
                ALGOTRADING_ID, from, from.plusSeconds(86400L * 181), BigDecimal.TEN,
                BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.M1_STREAM
        );
        BacktestRequest minuteStreamAtLimit = new BacktestRequest(
                ALGOTRADING_ID, from, from.plusSeconds(86400L * 180), BigDecimal.TEN,
                BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.M1_STREAM
        );
        BacktestRequest ohlcAtLimit = new BacktestRequest(
                ALGOTRADING_ID, from, from.plusSeconds(86400L * 180), BigDecimal.TEN,
                BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS
        );
        AlgotradingRuntimeConfig config = runtimeConfig();
        DecryptedBrokerCredentials credentials = credentials();
        BacktestReport report = report(false);

        assertThatThrownBy(() -> backtestService.runBacktest(minuteStreamTooLong))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("180");

        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.of(config));
        given(brokerCredentialsPort.loadCredentials(BROKER_CLIENT_ID)).willReturn(Optional.of(credentials));
        given(reportCacheService.buildCacheKey(ohlcAtLimit, config)).willReturn(CACHE_KEY);
        given(reportCacheService.findCachedReport(CACHE_KEY)).willReturn(Optional.empty());
        given(simulationRunner.run(ohlcAtLimit, config, BrokerCode.BYBIT, "linear")).willReturn(report);

        assertThat(backtestService.runBacktest(ohlcAtLimit)).isEqualTo(report);

        given(reportCacheService.buildCacheKey(minuteStreamAtLimit, config)).willReturn(CACHE_KEY);
        given(simulationRunner.run(minuteStreamAtLimit, config, BrokerCode.BYBIT, "linear")).willReturn(report);

        assertThat(backtestService.runBacktest(minuteStreamAtLimit)).isEqualTo(report);
    }

    @Test
    void submitBacktestReturnsCompletedImmediatelyOnCacheHit() {
        BacktestRequest request = validRequest();
        AlgotradingRuntimeConfig config = runtimeConfig();
        DecryptedBrokerCredentials credentials = credentials();
        BacktestReport cachedReport = report(true);

        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.of(config));
        given(brokerCredentialsPort.loadCredentials(BROKER_CLIENT_ID)).willReturn(Optional.of(credentials));
        given(reportCacheService.buildCacheKey(request, config)).willReturn(CACHE_KEY);
        given(reportCacheService.findCachedReport(CACHE_KEY)).willReturn(Optional.of(cachedReport));

        BacktestJobView job = backtestService.submitBacktest(request);

        assertThat(job.status()).isEqualTo(BacktestJobStatus.COMPLETED);
        assertThat(job.algotradingId()).isEqualTo(ALGOTRADING_ID);
        assertThat(job.report()).isEqualTo(cachedReport);
        assertThat(job.completedAt()).isNotNull();
        assertThat(job.progressPercent()).isEqualTo(BacktestConstants.PROGRESS_PERCENT_COMPLETE);
        assertThat(job.progressStage()).isEqualTo(BacktestConstants.PROGRESS_STAGE_COMPLETED);
        verifyNoInteractions(simulationRunner);
    }

    @Test
    void submitBacktestRunsAsynchronouslyToCompletedOnCacheMiss() throws Exception {
        BacktestRequest request = validRequest();
        AlgotradingRuntimeConfig config = runtimeConfig();
        DecryptedBrokerCredentials credentials = credentials();
        BacktestReport freshReport = report(false);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);

        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.of(config));
        given(brokerCredentialsPort.loadCredentials(BROKER_CLIENT_ID)).willReturn(Optional.of(credentials));
        given(reportCacheService.buildCacheKey(request, config)).willReturn(CACHE_KEY);
        given(reportCacheService.findCachedReport(CACHE_KEY)).willReturn(Optional.empty());
        given(simulationRunner.run(
                org.mockito.ArgumentMatchers.eq(request),
                org.mockito.ArgumentMatchers.eq(config),
                org.mockito.ArgumentMatchers.eq(BrokerCode.BYBIT),
                org.mockito.ArgumentMatchers.eq("linear"),
                org.mockito.ArgumentMatchers.any(BacktestProgressListener.class))).willAnswer(invocation -> {
            BacktestProgressListener listener = invocation.getArgument(4);
            listener.onProgress(BacktestConstants.FETCH_PROGRESS_MAX_PERCENT,
                    BacktestConstants.PROGRESS_STAGE_LOADING_MARKET_DATA);
            started.countDown();
            finish.await(5, TimeUnit.SECONDS);
            return freshReport;
        });

        BacktestJobView submitted = backtestService.submitBacktest(request);
        assertThat(submitted.status()).isEqualTo(BacktestJobStatus.RUNNING);
        assertThat(submitted.progressPercent()).isZero();
        assertThat(submitted.progressStage()).isEqualTo(BacktestConstants.PROGRESS_STAGE_STARTING);
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        BacktestJobView loading = backtestService.getBacktestJob(submitted.jobId());
        assertThat(loading.progressPercent()).isEqualTo(BacktestConstants.FETCH_PROGRESS_MAX_PERCENT);
        assertThat(loading.progressStage()).isEqualTo(BacktestConstants.PROGRESS_STAGE_LOADING_MARKET_DATA);

        finish.countDown();
        BacktestJobView completed = awaitFinalState(submitted.jobId());
        assertThat(completed.status()).isEqualTo(BacktestJobStatus.COMPLETED);
        assertThat(completed.report()).isEqualTo(freshReport);
        assertThat(completed.completedAt()).isNotNull();
        assertThat(completed.progressPercent()).isEqualTo(BacktestConstants.PROGRESS_PERCENT_COMPLETE);
        assertThat(completed.progressStage()).isEqualTo(BacktestConstants.PROGRESS_STAGE_COMPLETED);
        verify(reportCacheService).storeReport(CACHE_KEY, freshReport);
    }

    @Test
    void submitBacktestDeduplicatesConcurrentRunsForSameCacheKey() throws Exception {
        BacktestRequest request = validRequest();
        AlgotradingRuntimeConfig config = runtimeConfig();
        DecryptedBrokerCredentials credentials = credentials();
        BacktestReport freshReport = report(false);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);

        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.of(config));
        given(brokerCredentialsPort.loadCredentials(BROKER_CLIENT_ID)).willReturn(Optional.of(credentials));
        given(reportCacheService.buildCacheKey(request, config)).willReturn(CACHE_KEY);
        given(reportCacheService.findCachedReport(CACHE_KEY)).willReturn(Optional.empty());
        given(simulationRunner.run(
                org.mockito.ArgumentMatchers.eq(request),
                org.mockito.ArgumentMatchers.eq(config),
                org.mockito.ArgumentMatchers.eq(BrokerCode.BYBIT),
                org.mockito.ArgumentMatchers.eq("linear"),
                org.mockito.ArgumentMatchers.any(BacktestProgressListener.class))).willAnswer(invocation -> {
            started.countDown();
            finish.await(5, TimeUnit.SECONDS);
            return freshReport;
        });

        BacktestJobView first = backtestService.submitBacktest(request);
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        BacktestJobView second = backtestService.submitBacktest(request);

        assertThat(second.jobId()).isEqualTo(first.jobId());
        assertThat(second.status()).isEqualTo(BacktestJobStatus.RUNNING);

        finish.countDown();
        BacktestJobView completed = awaitFinalState(first.jobId());
        assertThat(completed.status()).isEqualTo(BacktestJobStatus.COMPLETED);
        verify(simulationRunner, times(1)).run(
                org.mockito.ArgumentMatchers.eq(request),
                org.mockito.ArgumentMatchers.eq(config),
                org.mockito.ArgumentMatchers.eq(BrokerCode.BYBIT),
                org.mockito.ArgumentMatchers.eq("linear"),
                org.mockito.ArgumentMatchers.any(BacktestProgressListener.class));
    }

    @Test
    void submitBacktestRecordsFailedWhenSimulationThrows() throws Exception {
        BacktestRequest request = validRequest();
        AlgotradingRuntimeConfig config = runtimeConfig();
        DecryptedBrokerCredentials credentials = credentials();

        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.of(config));
        given(brokerCredentialsPort.loadCredentials(BROKER_CLIENT_ID)).willReturn(Optional.of(credentials));
        given(reportCacheService.buildCacheKey(request, config)).willReturn(CACHE_KEY);
        given(reportCacheService.findCachedReport(CACHE_KEY)).willReturn(Optional.empty());
        given(simulationRunner.run(
                org.mockito.ArgumentMatchers.eq(request),
                org.mockito.ArgumentMatchers.eq(config),
                org.mockito.ArgumentMatchers.eq(BrokerCode.BYBIT),
                org.mockito.ArgumentMatchers.eq("linear"),
                org.mockito.ArgumentMatchers.any(BacktestProgressListener.class)))
                .willThrow(new IllegalStateException("Market history timeout"));

        BacktestJobView submitted = backtestService.submitBacktest(request);
        BacktestJobView failed = awaitFinalState(submitted.jobId());

        assertThat(failed.status()).isEqualTo(BacktestJobStatus.FAILED);
        assertThat(failed.errorMessage()).isEqualTo("Market history timeout");
        assertThat(failed.report()).isNull();
        assertThat(failed.completedAt()).isNotNull();
        assertThat(failed.progressPercent()).isZero();
    }

    @Test
    void getBacktestJobThrowsResourceNotFoundForUnknownJobId() {
        assertThatThrownBy(() -> backtestService.getBacktestJob("unknown-job"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private BacktestJobView awaitFinalState(String jobId) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        BacktestJobView current = backtestService.getBacktestJob(jobId);
        while (current.status() == BacktestJobStatus.RUNNING && System.nanoTime() < deadline) {
            Thread.sleep(10L);
            current = backtestService.getBacktestJob(jobId);
        }
        return current;
    }

    private static BacktestRequest validRequest() {
        return new BacktestRequest(
                ALGOTRADING_ID,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-10T00:00:00Z"),
                new BigDecimal("10000"),
                new BigDecimal("0.1"),
                new BigDecimal("0.05"),
                BacktestTickMode.OHLC_4_TICKS
        );
    }

    private static AlgotradingRuntimeConfig runtimeConfig() {
        return Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "algotradingId"), ALGOTRADING_ID)
                .set(Select.field(AlgotradingRuntimeConfig.class, "brokerClientId"), BROKER_CLIENT_ID)
                .create();
    }

    private static DecryptedBrokerCredentials credentials() {
        return new DecryptedBrokerCredentials(
                BROKER_CLIENT_ID,
                BrokerCode.BYBIT,
                "key",
                "secret",
                true,
                null,
                "linear"
        );
    }

    private static BacktestReport report(boolean cached) {
        return Instancio.of(BacktestReport.class)
                .set(Select.field(BacktestReport.class, "algotradingId"), ALGOTRADING_ID)
                .set(Select.field(BacktestReport.class, "cached"), cached)
                .set(Select.field(BacktestReport.class, "trades"), List.of())
                .set(Select.field(BacktestReport.class, "timeframeSummaries"), List.of())
                .set(Select.field(BacktestReport.class, "orchestratorSwitches"), List.of())
                .create();
    }
}
