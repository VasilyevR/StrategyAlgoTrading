package rv.trading.strategy.engine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.engine.core.backtest.BacktestConstants;
import rv.trading.strategy.engine.core.backtest.BacktestReportCacheService;
import rv.trading.strategy.engine.core.backtest.BacktestSimulationRunner;
import rv.trading.strategy.engine.core.port.credentials.BrokerCredentialsPort;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import rv.trading.strategy.engine.service.exception.ResourceNotFoundException;

import java.time.Duration;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class BacktestService {

    private static final Duration MAX_RANGE = Duration.ofDays(BacktestConstants.MAX_HISTORY_RANGE_DAYS);

    private final RuntimeConfigPort runtimeConfigPort;

    private final BrokerCredentialsPort brokerCredentialsPort;

    private final BacktestSimulationRunner simulationRunner;

    private final BacktestReportCacheService reportCacheService;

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
        if (Duration.between(request.from(), request.to()).compareTo(MAX_RANGE) > 0) {
            throw new IllegalArgumentException(
                    "Requested range exceeds maximum of " + BacktestConstants.MAX_HISTORY_RANGE_DAYS + " days");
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
        if (request.tickMode() == null) {
            throw new IllegalArgumentException("tickMode is required");
        }
    }
}
