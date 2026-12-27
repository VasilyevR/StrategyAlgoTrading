package rv.trading.strategy.engine.service;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.BacktestJobView;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.contracts.enums.BacktestJobStatus;
import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.engine.core.backtest.BacktestConstants;
import rv.trading.strategy.engine.core.backtest.BacktestJobProgress;
import rv.trading.strategy.engine.core.backtest.BacktestJobStore;
import rv.trading.strategy.engine.core.backtest.BacktestReportCacheService;
import rv.trading.strategy.engine.core.backtest.BacktestSimulationRunner;
import rv.trading.strategy.engine.core.port.credentials.BrokerCredentialsPort;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import rv.trading.strategy.engine.service.exception.ResourceNotFoundException;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Service
@RequiredArgsConstructor
public class BacktestService {

    private final RuntimeConfigPort runtimeConfigPort;

    private final BrokerCredentialsPort brokerCredentialsPort;

    private final BacktestSimulationRunner simulationRunner;

    private final BacktestReportCacheService reportCacheService;

    private final BacktestJobStore jobStore;

    private final ConcurrentHashMap<String, String> activeJobIdsByCacheKey = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, BacktestJobProgress> progressByJobId = new ConcurrentHashMap<>();

    private final ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor();

    public BacktestReport runBacktest(BacktestRequest request) {
        validateRequest(request);

        AlgotradingRuntimeConfig config = runtimeConfigPort.loadConfig(request.algotradingId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Algotrading config", request.algotradingId()));

        DecryptedBrokerCredentials credentials = brokerCredentialsPort.loadCredentials(config.brokerClientId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Broker credentials", config.brokerClientId()));

        String cacheKey = reportCacheService.buildCacheKey(request, config);
        Optional<BacktestReport> cachedReport = reportCacheService.findCachedReport(cacheKey);
        if (cachedReport.isPresent()) {
            log.debug("Returning cached backtest report for algotradingId={}", request.algotradingId());
            return cachedReport.get();
        }

        BacktestReport report = simulationRunner.run(
                request,
                config,
                credentials.brokerCode(),
                credentials.marketCategory()
        );
        reportCacheService.storeReport(cacheKey, report);
        return report;
    }

    public BacktestJobView submitBacktest(BacktestRequest request) {
        validateRequest(request);

        AlgotradingRuntimeConfig config = runtimeConfigPort.loadConfig(request.algotradingId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Algotrading config", request.algotradingId()));

        DecryptedBrokerCredentials credentials = brokerCredentialsPort.loadCredentials(config.brokerClientId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Broker credentials", config.brokerClientId()));

        String cacheKey = reportCacheService.buildCacheKey(request, config);
        Optional<BacktestReport> cachedReport = reportCacheService.findCachedReport(cacheKey);
        if (cachedReport.isPresent()) {
            log.debug("Returning cached backtest job immediately for algotradingId={}", request.algotradingId());
            Instant now = Instant.now();
            return new BacktestJobView(
                    UUID.randomUUID().toString(),
                    request.algotradingId(),
                    BacktestJobStatus.COMPLETED,
                    cachedReport.get(),
                    null,
                    now,
                    now,
                    BacktestConstants.PROGRESS_PERCENT_COMPLETE,
                    BacktestConstants.PROGRESS_STAGE_COMPLETED
            );
        }

        Optional<BacktestJobView> activeJob = findActiveRunningJob(cacheKey);
        if (activeJob.isPresent()) {
            return activeJob.get();
        }

        String jobId = UUID.randomUUID().toString();
        Instant createdAt = Instant.now();
        BacktestJobView runningJob = new BacktestJobView(
                jobId,
                request.algotradingId(),
                BacktestJobStatus.RUNNING,
                null,
                null,
                createdAt,
                null,
                BacktestConstants.PROGRESS_PERCENT_START,
                BacktestConstants.PROGRESS_STAGE_STARTING
        );
        BacktestJobProgress progress = new BacktestJobProgress();
        progressByJobId.put(jobId, progress);
        jobStore.save(runningJob);
        activeJobIdsByCacheKey.put(cacheKey, jobId);

        executorService.submit(() -> executeAsyncJob(
                jobId, cacheKey, createdAt, request, config, credentials, progress));
        return runningJob;
    }

    public BacktestJobView getBacktestJob(String jobId) {
        return jobStore.findById(jobId)
                .map(this::withCurrentProgress)
                .orElseThrow(() -> new ResourceNotFoundException("Backtest job", jobId));
    }

    @PreDestroy
    void shutdownExecutor() {
        executorService.shutdown();
    }

    private Optional<BacktestJobView> findActiveRunningJob(String cacheKey) {
        String existingJobId = activeJobIdsByCacheKey.get(cacheKey);
        if (existingJobId == null) {
            return Optional.empty();
        }
        Optional<BacktestJobView> existingJob = jobStore.findById(existingJobId);
        if (existingJob.isPresent() && existingJob.get().status() == BacktestJobStatus.RUNNING) {
            return existingJob.map(this::withCurrentProgress);
        }
        activeJobIdsByCacheKey.remove(cacheKey, existingJobId);
        return Optional.empty();
    }

    private void executeAsyncJob(
            String jobId,
            String cacheKey,
            Instant createdAt,
            BacktestRequest request,
            AlgotradingRuntimeConfig config,
            DecryptedBrokerCredentials credentials,
            BacktestJobProgress progress
    ) {
        try {
            BacktestReport report = simulationRunner.run(
                    request,
                    config,
                    credentials.brokerCode(),
                    credentials.marketCategory(),
                    (percent, stage) -> updateProgress(
                            jobId, request.algotradingId(), createdAt, progress, percent, stage)
            );
            reportCacheService.storeReport(cacheKey, report);
            progress.complete();
            jobStore.save(new BacktestJobView(
                    jobId,
                    request.algotradingId(),
                    BacktestJobStatus.COMPLETED,
                    report,
                    null,
                    createdAt,
                    Instant.now(),
                    progress.progressPercent(),
                    progress.progressStage()
            ));
        } catch (RuntimeException exception) {
            log.warn("Backtest job {} failed for algotradingId={}: {}",
                    jobId, request.algotradingId(), exception.getMessage());
            jobStore.save(new BacktestJobView(
                    jobId,
                    request.algotradingId(),
                    BacktestJobStatus.FAILED,
                    null,
                    exception.getMessage(),
                    createdAt,
                    Instant.now(),
                    progress.progressPercent(),
                    progress.progressStage()
            ));
        } finally {
            activeJobIdsByCacheKey.remove(cacheKey, jobId);
            progressByJobId.remove(jobId, progress);
        }
    }

    private BacktestJobView withCurrentProgress(BacktestJobView job) {
        BacktestJobProgress progress = progressByJobId.get(job.jobId());
        if (progress == null || job.status() != BacktestJobStatus.RUNNING) {
            return job;
        }
        return new BacktestJobView(
                job.jobId(),
                job.algotradingId(),
                job.status(),
                job.report(),
                job.errorMessage(),
                job.createdAt(),
                job.completedAt(),
                progress.progressPercent(),
                progress.progressStage()
        );
    }

    private void updateProgress(
            String jobId,
            long algotradingId,
            Instant createdAt,
            BacktestJobProgress progress,
            int percent,
            String stage
    ) {
        progress.update(percent, stage);
        jobStore.save(new BacktestJobView(
                jobId,
                algotradingId,
                BacktestJobStatus.RUNNING,
                null,
                null,
                createdAt,
                null,
                progress.progressPercent(),
                progress.progressStage()
        ));
    }

    private static void validateRequest(BacktestRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Backtest request must not be null");
        }
        if (request.algotradingId() <= 0) {
            throw new IllegalArgumentException("algotradingId must be positive");
        }
        if (request.from() == null || request.to() == null) {
            throw new IllegalArgumentException("'from' and 'to' timestamps are required");
        }
        if (!request.from().isBefore(request.to())) {
            throw new IllegalArgumentException("'from' must be before 'to'");
        }
        if (request.tickMode() == null) {
            throw new IllegalArgumentException("tickMode is required");
        }
        int maxRangeDays = request.tickMode().maxRangeDays();
        if (Duration.between(request.from(), request.to()).compareTo(Duration.ofDays(maxRangeDays)) > 0) {
            throw new IllegalArgumentException(
                    "Requested range exceeds maximum of " + maxRangeDays + " days for tick mode " + request.tickMode()
            );
        }
        if (request.initialBalance() == null || request.initialBalance().signum() <= 0) {
            throw new IllegalArgumentException("initialBalance must be positive");
        }
        if (request.feeRatePercent() == null || request.feeRatePercent().signum() < 0) {
            throw new IllegalArgumentException("feeRatePercent must not be negative");
        }
        if (request.slippagePercent() == null || request.slippagePercent().signum() < 0) {
            throw new IllegalArgumentException("slippagePercent must not be negative");
        }
    }
}
