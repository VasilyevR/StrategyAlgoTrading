package rv.trading.strategy.engine.core.worker;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.SignalStatus;
import rv.trading.strategy.contracts.enums.SignalType;
import rv.trading.strategy.contracts.enums.TimeframeCode;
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
import rv.trading.strategy.engine.core.signal.OrchestratorConditionEvaluator;
import rv.trading.strategy.engine.core.signal.SignalBitMaskEvaluator;
import rv.trading.strategy.engine.core.signal.SignalEvaluationContext;
import rv.trading.strategy.engine.core.signal.SignalEvaluationResult;
import rv.trading.strategy.engine.core.signal.StrategyConfigValidator;
import rv.trading.strategy.engine.core.sizing.AccountMarginGuard;
import rv.trading.strategy.engine.core.sizing.OrderSizingException;
import rv.trading.strategy.engine.core.sizing.PositionSizer;
import rv.trading.strategy.engine.core.validation.TradingEngineBusinessError;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;
import rv.trading.strategy.engine.persistence.entity.SignalEntity;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
    private final Map<TimeframeCode, BarSeriesBuffer> buffersByTimeframe = new EnumMap<>(TimeframeCode.class);
    private final Set<TimeframeCode> pendingHistoryTimeframes = EnumSet.noneOf(TimeframeCode.class);
    private final Map<TimeframeCode, OrderSide> lastSignalDirectionByTimeframe = new EnumMap<>(TimeframeCode.class);
    private final Map<TimeframeCode, Instant> lastEntryBarBeginTimeByTimeframe = new EnumMap<>(TimeframeCode.class);
    private Instant lastHistoryCatchUpAttemptAt;
    private Instant lastTickLogAt = Instant.EPOCH;

    @Getter
    private AlgotradingRuntimeConfig config;
    @Getter
    private TimeframeCode activeTimeframe;
    private StrategyConfigValidator configValidator;
    private MarketHistoryPort marketHistoryPort;
    private BrokerExecutionPort brokerExecutionPort;
    private RuntimeConfigPort runtimeConfigPort;
    private WorkerPersistenceService persistenceService;
    private SignalBitMaskEvaluator signalEvaluator;
    private WorkerOrchestrationPolicy orchestration;
    private WorkerStopLossManager stopLossManager;
    private WorkerOrderExecutor orderExecutor;
    private boolean leveragePending;
    @Getter
    private volatile boolean stopped;

    public AlgotradingWorker() {
        this(Clock.systemUTC());
    }

    public AlgotradingWorker(Clock clock) {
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
        initialize(config, barSeriesBuffer, configValidator, marketHistoryPort,
                brokerExecutionPort, runtimeConfigPort, persistenceService,
                positionSizer, signalEvaluator, indicatorRegistry,
                new OrchestratorConditionEvaluator(indicatorRegistry));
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
                           IndicatorRegistry indicatorRegistry,
                           OrchestratorConditionEvaluator orchestratorConditionEvaluator) {
        initialize(config, barSeriesBuffer, configValidator, marketHistoryPort,
                brokerExecutionPort, runtimeConfigPort, persistenceService,
                positionSizer, signalEvaluator, indicatorRegistry,
                orchestratorConditionEvaluator, new AccountMarginGuard());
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
                           IndicatorRegistry indicatorRegistry,
                           OrchestratorConditionEvaluator orchestratorConditionEvaluator,
                           AccountMarginGuard accountMarginGuard) {
        this.config = config;
        this.activeTimeframe = config.timeframeCode();
        this.orchestration = new WorkerOrchestrationPolicy(
                config.orchestrator(), config.timeframeCode(), orchestratorConditionEvaluator);
        this.buffersByTimeframe.clear();
        this.buffersByTimeframe.put(config.timeframeCode(), barSeriesBuffer);
        for (TimeframeCode tf : orchestration.monitoredTimeframes()) {
            this.buffersByTimeframe.computeIfAbsent(tf, ignored -> new BarSeriesBuffer());
        }
        this.pendingHistoryTimeframes.clear();
        this.lastSignalDirectionByTimeframe.clear();
        this.lastEntryBarBeginTimeByTimeframe.clear();
        this.configValidator = configValidator;
        this.marketHistoryPort = marketHistoryPort;
        this.brokerExecutionPort = brokerExecutionPort;
        this.runtimeConfigPort = runtimeConfigPort;
        this.persistenceService = persistenceService;
        this.signalEvaluator = signalEvaluator;
        this.stopLossManager = new WorkerStopLossManager(
                config, this::activeBuffer, brokerExecutionPort, persistenceService, indicatorRegistry);
        this.orderExecutor = new WorkerOrderExecutor(
                config, this::activeBuffer, brokerExecutionPort, persistenceService,
                positionSizer, stopLossManager, accountMarginGuard);
        this.stopped = false;
        this.leveragePending = false;
        this.lastHistoryCatchUpAttemptAt = null;
    }

    public boolean acceptsTimeframe(TimeframeCode timeframeCode) {
        return timeframeCode != null && buffersByTimeframe.containsKey(timeframeCode);
    }

    boolean isHistoryPending() {
        return !pendingHistoryTimeframes.isEmpty();
    }

    boolean isLeveragePending() {
        return leveragePending;
    }

    public void warmUp() {
        lock.lock();
        try {
            configValidator.validate(config);
            syncLeverage();
            pendingHistoryTimeframes.clear();
            for (Map.Entry<TimeframeCode, BarSeriesBuffer> entry : buffersByTimeframe.entrySet()) {
                warmUpBuffer(entry.getKey(), entry.getValue());
            }
            lastHistoryCatchUpAttemptAt = null;

            loadInitialSignalDirections();
            stopped = false;

            log.debug("Worker warmed up: algotradingId={}, symbol={}, tf={}, monitoredTimeframes={}, barsInSeries={}, historyPending={}, lastDirection={}",
                    config.algotradingId(), config.symbol(), activeTimeframe,
                    buffersByTimeframe.keySet(), activeBuffer().series().getBarCount(),
                    isHistoryPending(), lastSignalDirectionByTimeframe.get(activeTimeframe));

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
            for (Map.Entry<TimeframeCode, BarSeriesBuffer> entry : buffersByTimeframe.entrySet()) {
                entry.getValue().applyTick(tick, entry.getKey());
            }

            Optional<PositionEntity> openPosition = persistenceService.loadOpenPosition(
                    config.brokerClientId(), config.instrumentPairId());
            if (openPosition.isPresent() && config.exitMode() == ExitMode.TRAILING_STOP) {
                return;
            }
            if (openPosition.isEmpty() && isOrchestratorEnabled() && !persistenceService.hasActiveOrders(
                    config.brokerClientId(), config.instrumentPairId())) {
                orchestration.resolveActivation(buffersByTimeframe).ifPresent(this::switchActiveTimeframe);
            }

            BarSeriesBuffer currentBuffer = activeBuffer();
            Optional<OrderSide> currentLastDirection = Optional.ofNullable(
                    lastSignalDirectionByTimeframe.get(activeTimeframe));
            Optional<PositionSide> openPositionSide = openPosition.map(PositionEntity::getSide);
            SignalEvaluationResult evaluation = signalEvaluator.evaluate(
                    currentBuffer.series(),
                    config,
                    new SignalEvaluationContext(openPositionSide, currentLastDirection)
            );

            Instant now = clock.instant();
            if (now.isAfter(lastTickLogAt.plusSeconds(TICK_LOG_INTERVAL_SECONDS))) {
                lastTickLogAt = now;
                log.debug("Tick heartbeat: algotradingId={}, tf={}, price={}, bars={}, snapshot={}, actions={}",
                        config.algotradingId(), activeTimeframe, tick.lastPrice(), currentBuffer.series().getBarCount(),
                        evaluation.indicatorSnapshot(), evaluation.actions());
            }

            if (evaluation.actions().isEmpty()) {
                if (openPosition.isEmpty() && DirectionBitMask.hasUp(evaluation.resolvedDirectionMask())) {
                    lastSignalDirectionByTimeframe.put(activeTimeframe, OrderSide.BUY);
                } else if (openPosition.isEmpty() && DirectionBitMask.hasDown(evaluation.resolvedDirectionMask())) {
                    lastSignalDirectionByTimeframe.put(activeTimeframe, OrderSide.SELL);
                }
                return;
            }

            List<SignalType> actions = orchestration.isEntryPaused(buffersByTimeframe, activeTimeframe)
                    ? exitActions(evaluation.actions())
                    : evaluation.actions();
            if (actions.isEmpty()) {
                return;
            }

            Instant currentBarBegin = currentBuffer.series().isEmpty()
                    ? null
                    : currentBuffer.series().getLastBar().getBeginTime();
            Instant lastEntryBarBegin = lastEntryBarBeginTimeByTimeframe.get(activeTimeframe);
            if (openPosition.isEmpty() && currentBarBegin != null && currentBarBegin.equals(lastEntryBarBegin)) {
                return;
            }

            SignalEntity signal = new SignalEntity();
            signal.setAlgotradingId(config.algotradingId());
            signal.setTimeframeCode(activeTimeframe);
            signal.setCandleOpenTime(tick.timestamp());
            signal.setSignalType(actions.get(0));
            signal.setTriggerPrice(tick.lastPrice());
            signal.setIndicatorSnapshot(new HashMap<>(evaluation.indicatorSnapshot()));
            if (persistenceService.signalExists(signal)) {
                log.debug("Skipping duplicate signal: algotradingId={}, timeframe={}, candleOpenTime={}, type={}",
                        signal.getAlgotradingId(), signal.getTimeframeCode(), signal.getCandleOpenTime(), signal.getSignalType());
                return;
            }
            try {
                signal = persistenceService.saveDetectedSignal(signal);
            } catch (DataIntegrityViolationException exception) {
                if (!persistenceService.signalExists(signal)) {
                    throw exception;
                }
                log.debug("Skipping concurrently persisted duplicate signal: algotradingId={}, type={}",
                        signal.getAlgotradingId(), signal.getSignalType());
                return;
            }

            try {
                for (SignalType action : actions) {
                    if (leveragePending && (action == SignalType.BUY_OPEN || action == SignalType.SELL_OPEN)) {
                        setLeverageWithDomainTranslation(effectiveLeverage());
                        leveragePending = false;
                    }
                    orderExecutor.executeAction(action, tick.lastPrice(), signal, currentBarBegin);
                    if (signal.getStatus() == SignalStatus.IGNORED
                            || signal.getStatus() == SignalStatus.FAILED
                            || signal.getStatus() == SignalStatus.DETECTED) {
                        return;
                    }
                }
                SignalType executedAction = actions.get(actions.size() - 1);
                OrderSide updatedDirection = switch (executedAction) {
                    case BUY_OPEN, SELL_CLOSE -> OrderSide.BUY;
                    case SELL_OPEN, BUY_CLOSE -> OrderSide.SELL;
                };
                lastSignalDirectionByTimeframe.put(activeTimeframe, updatedDirection);
                if (executedAction == SignalType.BUY_OPEN || executedAction == SignalType.SELL_OPEN) {
                    lastEntryBarBeginTimeByTimeframe.put(activeTimeframe, currentBarBegin);
                }
            } catch (ResourceAccessException | HttpServerErrorException exception) {
                persistenceService.updateSignalStatus(signal, SignalStatus.FAILED, exception.getMessage());
                log.warn("Transient broker I/O error during signal execution, keeping worker ACTIVE: algotradingId={}, signalId={}, error={}",
                        config.algotradingId(), signal.getId(), exception.getMessage());
            } catch (OrderSizingException exception) {
                if (exception.isInsufficientFunds()) {
                    lastEntryBarBeginTimeByTimeframe.put(activeTimeframe, currentBarBegin);
                    boolean isPureEntry = actions.size() == 1
                            && (actions.get(0) == SignalType.BUY_OPEN
                            || actions.get(0) == SignalType.SELL_OPEN);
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
            BarSeriesBuffer buffer = buffersByTimeframe.get(candle.timeframeCode());
            if (buffer == null) {
                return;
            }
            buffer.applyCandle(candle);

            log.debug("Candle closed: algotradingId={}, tf={}, openTime={}, close={}, bars={}, lastDirection={}",
                    config.algotradingId(), candle.timeframeCode(), candle.openTime(), candle.close(),
                    buffer.series().getBarCount(),
                    lastSignalDirectionByTimeframe.get(candle.timeframeCode()));

            if (orchestration.isStepTimeframe(candle.timeframeCode()) && isFlatWithoutActiveOrders()) {
                orchestration.resolveStep(activeTimeframe, buffer.series(), candle.openTime())
                        .ifPresent(this::switchActiveTimeframe);
            }

            if (candle.timeframeCode() != activeTimeframe || !stopLossManager.usesProtectiveStop()) {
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

    private BarSeriesBuffer activeBuffer() {
        return buffersByTimeframe.get(activeTimeframe);
    }

    private boolean isOrchestratorEnabled() {
        return config.orchestrator() != null && config.orchestrator().enabled();
    }

    private void warmUpBuffer(TimeframeCode timeframe, BarSeriesBuffer buffer) {
        try {
            List<CandleEvent> candles = marketHistoryPort.loadRecentCandles(
                    config.instrumentPairId(), timeframe, BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT);
            buffer.initialize(candles);
            if (candles.isEmpty()) {
                pendingHistoryTimeframes.add(timeframe);
            }
        } catch (ResourceAccessException | HttpServerErrorException exception) {
            buffer.initialize(List.of());
            pendingHistoryTimeframes.add(timeframe);
            log.warn("Transient market history error during warm-up, keeping worker ACTIVE with pending history: algotradingId={}, tf={}, error={}",
                    config.algotradingId(), timeframe, exception.getMessage());
        }
    }

    private void loadInitialSignalDirections() {
        lastSignalDirectionByTimeframe.clear();
        if (!isOrchestratorEnabled()) {
            persistenceService.loadLatestExecutedSignalDirection(config.algotradingId())
                    .ifPresent(direction -> lastSignalDirectionByTimeframe.put(activeTimeframe, direction));
            return;
        }
        for (TimeframeCode tf : buffersByTimeframe.keySet()) {
            persistenceService.loadLatestExecutedSignalDirection(config.algotradingId(), tf)
                    .ifPresent(direction -> lastSignalDirectionByTimeframe.put(tf, direction));
        }
    }

    private void switchActiveTimeframe(TimeframeCode target) {
        if (target == activeTimeframe) {
            return;
        }
        TimeframeCode previous = activeTimeframe;
        activeTimeframe = target;
        log.info("Orchestrator switched active timeframe: algotradingId={}, from={}, to={}",
                config.algotradingId(), previous, target);
        try {
            runtimeConfigPort.reportWorkerTimeframe(config.algotradingId(), target);
        } catch (RestClientException exception) {
            log.warn("Failed to report switched timeframe to portal-api: algotradingId={}, timeframe={}, error={}",
                    config.algotradingId(), target, exception.getMessage());
        }
    }

    private boolean isFlatWithoutActiveOrders() {
        return persistenceService.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()).isEmpty()
                && !persistenceService.hasActiveOrders(config.brokerClientId(), config.instrumentPairId());
    }

    private static List<SignalType> exitActions(List<SignalType> actions) {
        return actions.stream()
                .filter(action -> action == SignalType.BUY_CLOSE || action == SignalType.SELL_CLOSE)
                .toList();
    }

    private void catchUpHistoryIfPending() {
        if (pendingHistoryTimeframes.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        if (lastHistoryCatchUpAttemptAt != null
                && now.isBefore(lastHistoryCatchUpAttemptAt.plus(HISTORY_CATCH_UP_COOLDOWN))) {
            return;
        }
        lastHistoryCatchUpAttemptAt = now;
        try {
            Iterator<TimeframeCode> iterator = pendingHistoryTimeframes.iterator();
            while (iterator.hasNext()) {
                TimeframeCode tf = iterator.next();
                List<CandleEvent> candles = marketHistoryPort.loadRecentCandles(
                        config.instrumentPairId(), tf, BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT);
                if (!candles.isEmpty()) {
                    buffersByTimeframe.get(tf).initialize(candles);
                    iterator.remove();
                }
            }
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
