package rv.trading.strategy.engine.core.worker;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.SignalStatus;
import rv.trading.strategy.contracts.enums.SignalType;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.contracts.event.TickEvent;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.engine.core.indicator.DirectionBitMask;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;
import rv.trading.strategy.engine.core.port.execution.BrokerErrorReason;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionException;
import rv.trading.strategy.engine.core.port.history.MarketHistoryPort;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import rv.trading.strategy.engine.core.signal.SignalBitMaskEvaluator;
import rv.trading.strategy.engine.core.signal.SignalEvaluationContext;
import rv.trading.strategy.engine.core.signal.SignalEvaluationResult;
import rv.trading.strategy.engine.core.signal.StrategyConfigValidator;
import rv.trading.strategy.engine.core.sizing.OrderSizingException;
import rv.trading.strategy.engine.core.sizing.PositionSizer;
import rv.trading.strategy.engine.core.validation.TradingEngineBusinessError;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;
import rv.trading.strategy.engine.persistence.entity.SignalEntity;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

@Slf4j
public class AlgotradingWorker {
    public static final String MARKET_CLIENT_ORDER_PREFIX = "AT-MARKET-";
    public static final String STOP_CLIENT_ORDER_PREFIX = "AT-STOP-";
    private static final int CLIENT_ORDER_SUFFIX_LENGTH = 24;
    private static final long TICK_LOG_INTERVAL_SECONDS = 15L;
    static final Duration HISTORY_CATCH_UP_COOLDOWN = Duration.ofSeconds(10);

    private final ReentrantLock lock = new ReentrantLock();
    private final Clock clock;
    private Instant lastEntryBarBeginTime;
    private Instant lastHistoryCatchUpAttemptAt;
    private Instant lastTickLogAt = Instant.EPOCH;

    @Getter
    private AlgotradingRuntimeConfig config;
    private BarSeriesBuffer barSeriesBuffer;
    private StrategyConfigValidator configValidator;
    private MarketHistoryPort marketHistoryPort;
    private BrokerExecutionPort brokerExecutionPort;
    private RuntimeConfigPort runtimeConfigPort;
    private WorkerPersistenceService persistenceService;
    private SignalBitMaskEvaluator signalEvaluator;
    private WorkerStopLossManager stopLossManager;
    private WorkerOrderExecutor orderExecutor;
    private Optional<OrderSide> lastSignalDirection = Optional.empty();
    private boolean historyPending;
    private boolean leveragePending;
    @Getter
    private volatile boolean stopped;

    public AlgotradingWorker() {
        this(Clock.systemUTC());
    }

    AlgotradingWorker(Clock clock) {
        this.clock = clock;
    }

    public void initialize(AlgotradingRuntimeConfig config,
                           BarSeriesBuffer barSeriesBuffer,
                           StrategyConfigValidator configValidator,
                           MarketHistoryPort marketHistoryPort,
                           BrokerExecutionPort brokerExecutionPort,
                           RuntimeConfigPort runtimeConfigPort,
                           WorkerPersistenceService persistenceService,
                           PositionSizer positionSizer,
                           SignalBitMaskEvaluator signalEvaluator,
                           IndicatorRegistry indicatorRegistry) {
        this.config = config;
        this.barSeriesBuffer = barSeriesBuffer;
        this.configValidator = configValidator;
        this.marketHistoryPort = marketHistoryPort;
        this.brokerExecutionPort = brokerExecutionPort;
        this.runtimeConfigPort = runtimeConfigPort;
        this.persistenceService = persistenceService;
        this.signalEvaluator = signalEvaluator;
        this.stopLossManager = new WorkerStopLossManager(
                config, barSeriesBuffer, brokerExecutionPort, persistenceService, indicatorRegistry);
        this.orderExecutor = new WorkerOrderExecutor(
                config, barSeriesBuffer, brokerExecutionPort, persistenceService, positionSizer, stopLossManager);
        this.stopped = false;
        this.historyPending = false;
        this.leveragePending = false;
        this.lastHistoryCatchUpAttemptAt = null;
    }

    boolean isHistoryPending() {
        return historyPending;
    }

    boolean isLeveragePending() {
        return leveragePending;
    }

    public void warmUp() {
        lock.lock();
        try {
            configValidator.validate(config);
            syncLeverage();
            int loadedCount = 0;
            try {
                List<CandleEvent> candles = marketHistoryPort.loadRecentCandles(
                        config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT);
                barSeriesBuffer.initialize(candles);
                loadedCount = candles.size();
                historyPending = candles.isEmpty();
            } catch (ResourceAccessException | HttpServerErrorException exception) {
                barSeriesBuffer.initialize(List.of());
                historyPending = true;
                log.warn("Transient market history error during warm-up, keeping worker ACTIVE with pending history: algotradingId={}, error={}",
                        config.algotradingId(), exception.getMessage());
            }
            lastHistoryCatchUpAttemptAt = null;

            lastSignalDirection = persistenceService.loadLatestExecutedSignalDirection(config.algotradingId());
            stopped = false;

            log.debug("Worker warmed up: algotradingId={}, symbol={}, tf={}, loadedCandles={}, barsInSeries={}, historyPending={}, lastDirection={}",
                    config.algotradingId(), config.symbol(), config.timeframeCode(),
                    loadedCount, barSeriesBuffer.series().getBarCount(), historyPending, lastSignalDirection.orElse(null));

            try {
                runtimeConfigPort.reportWorkerStatus(config.algotradingId(), AlgotradingStatus.ACTIVE, null);
            } catch (ResourceAccessException | HttpServerErrorException exception) {
                log.warn("Transient portal-api error reporting ACTIVE status during warm-up, keeping worker ACTIVE: algotradingId={}, error={}",
                        config.algotradingId(), exception.getMessage());
            }
        } catch (RuntimeException exception) {
            stopWithError(errorMessageOf(exception));
        } finally {
            lock.unlock();
        }
    }

    public void onTick(TickEvent tick) {
        lock.lock();
        try {
            if (stopped) {
                return;
            }
            catchUpHistoryIfPending();
            barSeriesBuffer.applyTick(tick, config.timeframeCode());
            Optional<PositionEntity> openPosition = persistenceService.loadOpenPosition(
                    config.brokerClientId(), config.instrumentPairId());
            Optional<PositionSide> openPositionSide = openPosition.map(PositionEntity::getSide);
            SignalEvaluationResult evaluation = signalEvaluator.evaluate(
                    barSeriesBuffer.series(),
                    config,
                    new SignalEvaluationContext(openPositionSide, lastSignalDirection)
            );

            Instant now = clock.instant();
            if (now.isAfter(lastTickLogAt.plusSeconds(TICK_LOG_INTERVAL_SECONDS))) {
                lastTickLogAt = now;
                log.debug("Tick heartbeat: algotradingId={}, price={}, bars={}, snapshot={}, actions={}",
                        config.algotradingId(), tick.lastPrice(), barSeriesBuffer.series().getBarCount(),
                        evaluation.indicatorSnapshot(), evaluation.actions());
            }

            if (evaluation.actions().isEmpty()) {
                if (openPosition.isEmpty() && DirectionBitMask.hasUp(evaluation.resolvedDirectionMask())) {
                    lastSignalDirection = Optional.of(OrderSide.BUY);
                } else if (openPosition.isEmpty() && DirectionBitMask.hasDown(evaluation.resolvedDirectionMask())) {
                    lastSignalDirection = Optional.of(OrderSide.SELL);
                }
                return;
            }

            Instant currentBarBegin = barSeriesBuffer.series().isEmpty()
                    ? null
                    : barSeriesBuffer.series().getLastBar().getBeginTime();
            if (openPosition.isEmpty() && currentBarBegin != null && currentBarBegin.equals(lastEntryBarBeginTime)) {
                return;
            }

            SignalEntity signal = new SignalEntity();
            signal.setAlgotradingId(config.algotradingId());
            signal.setCandleOpenTime(tick.timestamp());
            signal.setSignalType(evaluation.actions().get(0));
            signal.setTriggerPrice(tick.lastPrice());
            signal.setIndicatorSnapshot(new HashMap<>(evaluation.indicatorSnapshot()));
            signal = persistenceService.saveDetectedSignal(signal);

            try {
                for (SignalType action : evaluation.actions()) {
                    if (leveragePending && (action == SignalType.BUY_OPEN || action == SignalType.SELL_OPEN)) {
                        setLeverageWithDomainTranslation(effectiveLeverage());
                        leveragePending = false;
                    }
                    orderExecutor.executeAction(action, tick.lastPrice(), signal);
                    if (signal.getStatus() == SignalStatus.IGNORED
                            || signal.getStatus() == SignalStatus.FAILED
                            || signal.getStatus() == SignalStatus.DETECTED) {
                        return;
                    }
                }
                SignalType executedAction = evaluation.actions().get(evaluation.actions().size() - 1);
                lastSignalDirection = switch (executedAction) {
                    case BUY_OPEN, SELL_CLOSE -> Optional.of(OrderSide.BUY);
                    case SELL_OPEN, BUY_CLOSE -> Optional.of(OrderSide.SELL);
                };
                if (executedAction == SignalType.BUY_OPEN || executedAction == SignalType.SELL_OPEN) {
                    lastEntryBarBeginTime = currentBarBegin;
                }
            } catch (ResourceAccessException | HttpServerErrorException exception) {
                persistenceService.updateSignalStatus(signal, SignalStatus.FAILED, exception.getMessage());
                log.warn("Transient broker I/O error during signal execution, keeping worker ACTIVE: algotradingId={}, signalId={}, error={}",
                        config.algotradingId(), signal.getId(), exception.getMessage());
            } catch (OrderSizingException exception) {
                if (exception.isInsufficientFunds()) {
                    lastEntryBarBeginTime = currentBarBegin;
                    boolean isPureEntry = evaluation.actions().size() == 1
                            && (evaluation.actions().get(0) == SignalType.BUY_OPEN
                            || evaluation.actions().get(0) == SignalType.SELL_OPEN);
                    SignalStatus nextStatus = isPureEntry ? SignalStatus.IGNORED : SignalStatus.EXECUTED;
                    persistenceService.updateSignalStatus(signal, nextStatus, exception.getMessage());
                    log.warn("Entry skipped due to insufficient funds, keeping worker ACTIVE: algotradingId={}, signalId={}, reason={}",
                            config.algotradingId(), signal.getId(), exception.getMessage());
                } else {
                    persistenceService.updateSignalStatus(signal, SignalStatus.FAILED, exception.getMessage());
                    stopWithError(exception.getMessage());
                }
            } catch (RuntimeException exception) {
                persistenceService.updateSignalStatus(signal, SignalStatus.FAILED, exception.getMessage());
                stopWithError(errorMessageOf(exception));
            }
        } catch (RuntimeException exception) {
            stopWithError(errorMessageOf(exception));
        } finally {
            lock.unlock();
        }
    }

    public void onCandleClosed(CandleEvent candle) {
        lock.lock();
        try {
            if (stopped) {
                return;
            }
            barSeriesBuffer.applyCandle(candle);

            log.debug("Candle closed: algotradingId={}, openTime={}, close={}, bars={}, lastDirection={}",
                    config.algotradingId(), candle.openTime(), candle.close(),
                    barSeriesBuffer.series().getBarCount(),
                    lastSignalDirection.orElse(null));

            if (!stopLossManager.usesProtectiveStop()) {
                return;
            }
            Optional<PositionEntity> openPosition = persistenceService.loadOpenPosition(
                    config.brokerClientId(), config.instrumentPairId());
            if (openPosition.isEmpty()) {
                return;
            }
            stopLossManager.trailStopLoss(openPosition.get(), candle.close());
        } catch (ResourceAccessException | HttpServerErrorException exception) {
            log.warn("Transient broker I/O error on candle close, keeping worker ACTIVE: algotradingId={}, error={}",
                    config.algotradingId(), exception.getMessage());
        } catch (RuntimeException exception) {
            stopWithError(errorMessageOf(exception));
        } finally {
            lock.unlock();
        }
    }

    public void stop() {
        stop(true);
    }

    public void shutdown() {
        stop(false);
    }

    public void ensureStopLossForPosition(Long positionId) {
        lock.lock();
        try {
            if (stopped) {
                return;
            }
            stopLossManager.ensureStopLossForPosition(positionId);
        } catch (ResourceAccessException | HttpServerErrorException exception) {
            log.warn("Transient broker I/O error ensuring stop loss, keeping worker ACTIVE: algotradingId={}, positionId={}, error={}",
                    config.algotradingId(), positionId, exception.getMessage());
        } catch (RuntimeException exception) {
            stopWithError(errorMessageOf(exception));
        } finally {
            lock.unlock();
        }
    }

    private void stop(boolean reportStatus) {
        lock.lock();
        try {
            stopped = true;
            if (reportStatus) {
                runtimeConfigPort.reportWorkerStatus(config.algotradingId(), AlgotradingStatus.STOPPED, null);
            }
        } finally {
            lock.unlock();
        }
    }

    private void stopWithError(String errorMessage) {
        stopped = true;
        try {
            runtimeConfigPort.reportWorkerStatus(config.algotradingId(), AlgotradingStatus.ERROR, errorMessage);
        } catch (RestClientException exception) {
            log.warn("Failed to report ERROR status to portal-api: algotradingId={}, errorMessage={}, cause={}",
                    config.algotradingId(), errorMessage, exception.getMessage());
        }
    }

    private void syncLeverage() {
        int leverage = effectiveLeverage();
        try {
            setLeverageWithDomainTranslation(leverage);
            leveragePending = false;
        } catch (ResourceAccessException | HttpServerErrorException exception) {
            leveragePending = true;
            log.warn("Transient broker error syncing leverage during warm-up, keeping worker ACTIVE with pending leverage: algotradingId={}, leverage={}, error={}",
                    config.algotradingId(), leverage, exception.getMessage());
        }
    }

    private void setLeverageWithDomainTranslation(int leverage) {
        try {
            brokerExecutionPort.setLeverage(
                    config.brokerClientId(), config.instrumentPairId(), config.symbol(), leverage);
        } catch (BrokerExecutionException exception) {
            if (exception.getReason() == BrokerErrorReason.PORTFOLIO_MARGIN_LEVERAGE_UNSUPPORTED) {
                throw new BusinessValidationException(
                        TradingEngineBusinessError.PORTFOLIO_MARGIN_LEVERAGE_UNSUPPORTED,
                        TradingEngineBusinessError.PORTFOLIO_MARGIN_LEVERAGE_UNSUPPORTED.messageTemplate().formatted(leverage));
            }
            throw exception;
        }
    }

    private int effectiveLeverage() {
        return config.leverage() == null ? 1 : config.leverage();
    }

    private void catchUpHistoryIfPending() {
        if (!historyPending) {
            return;
        }
        Instant now = clock.instant();
        if (lastHistoryCatchUpAttemptAt != null
                && now.isBefore(lastHistoryCatchUpAttemptAt.plus(HISTORY_CATCH_UP_COOLDOWN))) {
            return;
        }
        lastHistoryCatchUpAttemptAt = now;
        try {
            List<CandleEvent> candles = marketHistoryPort.loadRecentCandles(
                    config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT);
            if (candles.isEmpty()) {
                return;
            }
            barSeriesBuffer.initialize(candles);
            historyPending = false;
        } catch (ResourceAccessException | HttpServerErrorException exception) {
            log.warn("Transient market history error during catch-up, keeping worker ACTIVE: algotradingId={}, error={}",
                    config.algotradingId(), exception.getMessage());
        }
    }

    static String uniqueClientOrderId(String prefix) {
        String compactUuid = UUID.randomUUID().toString().replace("-", "")
                .substring(0, CLIENT_ORDER_SUFFIX_LENGTH);
        return prefix + compactUuid;
    }

    private static String errorMessageOf(RuntimeException exception) {
        String message = exception.getMessage();
        return (message == null || message.isBlank())
                ? exception.getClass().getSimpleName()
                : message;
    }
}
