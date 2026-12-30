package rv.trading.strategy.engine.core.worker;

import org.awaitility.Awaitility;
import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ta4j.core.BarSeries;
import org.springframework.web.client.ResourceAccessException;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.OrchestratorConditionConfig;
import rv.trading.strategy.contracts.dto.internal.OrchestratorRuntimeConfig;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.BotControlCommand;
import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.BotControlEvent;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.contracts.event.TickEvent;
import rv.trading.strategy.engine.core.indicator.DirectionBitMask;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;
import rv.trading.strategy.engine.core.port.history.MarketHistoryPort;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import rv.trading.strategy.engine.core.signal.SignalBitMaskEvaluator;
import rv.trading.strategy.engine.core.signal.SignalEvaluationResult;
import rv.trading.strategy.engine.core.signal.StrategyConfigValidator;
import rv.trading.strategy.engine.core.sizing.PositionSizer;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AlgotradingWorkerManagerTest {

    private static final String SYMBOL = "BTCUSD";

    @Mock
    private RuntimeConfigPort runtimeConfigPort;

    @Mock
    private StrategyConfigValidator configValidator;

    @Mock
    private MarketHistoryPort marketHistoryPort;

    @Mock
    private BrokerExecutionPort broker;

    @Mock
    private WorkerPersistenceService persistence;

    @Mock
    private PositionSizer positionSizer;

    @Mock
    private SignalBitMaskEvaluator signalEvaluator;

    @Mock
    private IndicatorRegistry indicatorRegistry;

    private AlgotradingWorkerManager manager;

    @BeforeEach
    void setUp() {
        manager = new AlgotradingWorkerManager(runtimeConfigPort, configValidator, marketHistoryPort,
                broker, persistence, positionSizer, signalEvaluator, indicatorRegistry);
    }

    @AfterEach
    void stopManager() {
        manager.stop();
    }

    @Test
    void startStopAndReloadManageWorkers() {
        AlgotradingRuntimeConfig config = config(7L, 11L, 19L, TimeframeCode.M1);
        when(runtimeConfigPort.loadConfig(config.algotradingId())).thenReturn(Optional.of(config));

        manager.startWorker(config);
        awaitLatestSignalLoads(1);
        manager.stopWorker(config.algotradingId());
        verify(runtimeConfigPort).reportWorkerStatus(config.algotradingId(), AlgotradingStatus.STOPPED, null);

        manager.reloadWorker(config.algotradingId());
        awaitLatestSignalLoads(2);
        verify(runtimeConfigPort).loadConfig(config.algotradingId());
    }

    @Test
    void startWorkerIsIdempotentForAnActiveWorker() {
        AlgotradingRuntimeConfig config = config(7L, 11L, 19L, TimeframeCode.M1);
        when(marketHistoryPort.loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT))
                .thenReturn(List.of());
        when(persistence.loadLatestExecutedSignalDirection(config.algotradingId()))
                .thenReturn(Optional.empty());

        manager.startWorker(config);
        manager.startWorker(config);

        awaitLatestSignalLoads(1);
        verify(persistence, times(1)).loadLatestExecutedSignalDirection(config.algotradingId());
    }

    @Test
    void workerProcessesWarmUpBeforeTicksAndTicksInSubmissionOrder() throws InterruptedException {
        AlgotradingRuntimeConfig config = config(7L, 11L, 19L, TimeframeCode.M1);
        when(marketHistoryPort.loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT))
                .thenReturn(List.of());
        when(persistence.loadLatestExecutedSignalDirection(config.algotradingId()))
                .thenReturn(Optional.empty());
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.empty());
        ConcurrentLinkedQueue<Double> processedPrices = new ConcurrentLinkedQueue<>();
        CountDownLatch processedTicks = new CountDownLatch(3);
        when(signalEvaluator.evaluate(any(BarSeries.class), any(AlgotradingRuntimeConfig.class), any()))
                .thenAnswer(invocation -> {
                    BarSeries series = invocation.getArgument(0, BarSeries.class);
                    processedPrices.add(series.getLastBar().getClosePrice().doubleValue());
                    processedTicks.countDown();
                    return evaluation();
                });

        manager.startWorker(config);
        manager.dispatchTick(tickWithPrice(19L, 100));
        manager.dispatchTick(tickWithPrice(19L, 101));
        manager.dispatchTick(tickWithPrice(19L, 102));
        manager.dispatchCandle(candle(19L, TimeframeCode.M1, true));

        org.junit.jupiter.api.Assertions.assertTrue(processedTicks.await(2, TimeUnit.SECONDS));
        Awaitility.await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                verify(persistence, times(4)).loadOpenPosition(config.brokerClientId(), config.instrumentPairId()));
        org.assertj.core.api.Assertions.assertThat(processedPrices).containsExactly(100.0, 101.0, 102.0);
        InOrder inOrder = inOrder(configValidator, marketHistoryPort, persistence, runtimeConfigPort, signalEvaluator);
        inOrder.verify(configValidator).validate(config);
        inOrder.verify(marketHistoryPort).loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT);
        inOrder.verify(persistence).loadLatestExecutedSignalDirection(config.algotradingId());
        inOrder.verify(runtimeConfigPort).reportWorkerStatus(config.algotradingId(), AlgotradingStatus.ACTIVE, null);
        inOrder.verify(signalEvaluator).evaluate(any(BarSeries.class), eq(config), any());
        verify(signalEvaluator, times(3)).evaluate(any(BarSeries.class), eq(config), any());
    }

    @Test
    void controlEventsStartStopAndReloadWorkers() {
        AlgotradingRuntimeConfig config = config(7L, 11L, 19L, TimeframeCode.M1);
        when(runtimeConfigPort.loadConfig(config.algotradingId())).thenReturn(Optional.of(config));

        manager.handleControlEvent(controlEvent(config.algotradingId(), BotControlCommand.START));
        awaitLatestSignalLoads(1);
        manager.handleControlEvent(controlEvent(config.algotradingId(), BotControlCommand.STOP));
        verify(runtimeConfigPort).reportWorkerStatus(config.algotradingId(), AlgotradingStatus.STOPPED, null);
        manager.handleControlEvent(controlEvent(config.algotradingId(), BotControlCommand.RELOAD_PARAMS));
        awaitLatestSignalLoads(2);

        verify(runtimeConfigPort, times(2)).loadConfig(config.algotradingId());
    }

    @Test
    void dispatchesTicksByInstrumentAndCandlesByInstrumentTimeframeAndClosedFlag() {
        when(persistence.loadLatestExecutedSignalDirection(anyLong())).thenReturn(Optional.empty());
        when(persistence.loadOpenPosition(anyLong(), anyLong())).thenReturn(Optional.empty());
        when(signalEvaluator.evaluate(any(BarSeries.class), any(AlgotradingRuntimeConfig.class), any()))
                .thenReturn(Instancio.of(SignalEvaluationResult.class)
                        .set(Select.field(SignalEvaluationResult.class, "actions"), List.of())
                        .set(Select.field(SignalEvaluationResult.class, "resolvedDirectionMask"), DirectionBitMask.empty())
                        .set(Select.field(SignalEvaluationResult.class, "indicatorSnapshot"), Map.of())
                        .create());
        AlgotradingRuntimeConfig oneMinute = config(7L, 11L, 19L, TimeframeCode.M1);
        AlgotradingRuntimeConfig oneHour = config(8L, 12L, 19L, TimeframeCode.H1);
        AlgotradingRuntimeConfig otherInstrument = config(9L, 13L, 20L, TimeframeCode.M1);
        manager.startWorker(oneMinute);
        manager.startWorker(oneHour);
        manager.startWorker(otherInstrument);
        awaitLatestSignalLoads(3);
        clearInvocations(persistence, signalEvaluator);

        manager.dispatchTick(tick(19L));
        Awaitility.await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                verify(signalEvaluator, times(2)).evaluate(any(BarSeries.class), any(), any()));
        verify(persistence, times(2)).loadOpenPosition(anyLong(), eq(19L));
        verify(persistence, never()).loadOpenPosition(anyLong(), eq(20L));

        clearInvocations(persistence, signalEvaluator);
        manager.dispatchTick(tick(21L));
        verify(signalEvaluator, never()).evaluate(any(BarSeries.class), any(), any());
        verify(persistence, never()).loadOpenPosition(anyLong(), anyLong());

        clearInvocations(persistence, signalEvaluator);
        manager.dispatchCandle(candle(19L, TimeframeCode.M1, true));
        Awaitility.await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                verify(persistence).loadOpenPosition(11L, 19L));
        verify(persistence, never()).loadOpenPosition(12L, 19L);
        verify(persistence, never()).loadOpenPosition(13L, 20L);

        clearInvocations(persistence);
        manager.dispatchCandle(candle(19L, TimeframeCode.H1, true));
        Awaitility.await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                verify(persistence).loadOpenPosition(12L, 19L));
        verify(persistence, never()).loadOpenPosition(11L, 19L);

        clearInvocations(persistence);
        manager.dispatchCandle(candle(21L, TimeframeCode.M1, true));
        verify(persistence, never()).loadOpenPosition(anyLong(), anyLong());
        verify(persistence, never()).loadOpenPosition(11L, 19L);
        verify(persistence, never()).loadOpenPosition(13L, 20L);

        clearInvocations(persistence);
        manager.dispatchCandle(candle(19L, TimeframeCode.M1, false));
        verify(persistence, never()).loadOpenPosition(anyLong(), anyLong());
    }

    @Test
    void dispatchCandleRoutesAllOrchestratedTimeframesToWorker() {
        AlgotradingRuntimeConfig base = config(7L, 11L, 19L, TimeframeCode.M15);
        OrchestratorRuntimeConfig orchestrator = new OrchestratorRuntimeConfig(
                true,
                OrchestratorMode.PRIORITY_STICKY,
                null,
                List.of(TimeframeCode.M15, TimeframeCode.M5, TimeframeCode.M1),
                List.of(new OrchestratorConditionConfig(
                        IndicatorCode.MACD, Map.of(), "macd",
                        ComparisonOperator.LT,
                        OrchestratorRightOperandType.THRESHOLD, BigDecimal.ZERO, null, Map.of(), null, 1,
                        OrchestratorActionType.ACTIVATE
                ))
        );
        AlgotradingRuntimeConfig orchestrated = new AlgotradingRuntimeConfig(
                base.algotradingId(), base.brokerClientId(), base.instrumentPairId(),
                base.symbol(), base.timeframeCode(), base.directionMode(),
                base.exitMode(), base.sizingMode(), base.orderVolume(),
                base.tickSize(), base.stepSize(), base.minOrderQty(),
                base.maxOrderQty(), base.minNotionalValue(), base.leverage(),
                base.indicators(), orchestrator
        );
        manager.startWorker(orchestrated);
        Awaitility.await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                verify(persistence).loadLatestExecutedSignalDirection(7L, TimeframeCode.M15));
        clearInvocations(persistence);

        manager.dispatchCandle(candle(19L, TimeframeCode.M15, true));
        Awaitility.await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                verify(persistence).loadOpenPosition(11L, 19L));
    }

    @Test
    void lifecycleStartLoadsActiveConfigs() {
        AlgotradingRuntimeConfig config = config(7L, 11L, 19L, TimeframeCode.M1);
        when(runtimeConfigPort.loadActiveConfigs()).thenReturn(List.of(config));

        manager.start();

        Awaitility.await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                verify(persistence).loadLatestExecutedSignalDirection(config.algotradingId()));
        verify(runtimeConfigPort).loadActiveConfigs();
        org.assertj.core.api.Assertions.assertThat(manager.isRunning()).isTrue();
    }

    @Test
    void lifecycleStartRetriesInBackgroundWhenPortalApiIsTemporarilyUnavailable() {
        AlgotradingRuntimeConfig config = config(7L, 11L, 19L, TimeframeCode.M1);
        manager = new AlgotradingWorkerManager(runtimeConfigPort, configValidator, marketHistoryPort,
                broker, persistence, positionSizer, signalEvaluator, indicatorRegistry, 10L);
        when(runtimeConfigPort.loadActiveConfigs())
                .thenThrow(new ResourceAccessException("portal-api starting"))
                .thenReturn(List.of(config));

        manager.start();

        org.assertj.core.api.Assertions.assertThat(manager.isRunning()).isTrue();
        Awaitility.await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                verify(persistence).loadLatestExecutedSignalDirection(config.algotradingId()));
        verify(runtimeConfigPort, times(2)).loadActiveConfigs();
    }

    @Test
    void handleControlEventReloadParamsReplacesActiveWorkerWithUpdatedConfig() {
        AlgotradingRuntimeConfig initial = config(7L, 11L, 19L, TimeframeCode.M1);
        manager.startWorker(initial);
        awaitLatestSignalLoads(1);
        clearInvocations(persistence, broker, runtimeConfigPort);

        OrchestratorRuntimeConfig updatedOrchestrator = new OrchestratorRuntimeConfig(
                true,
                OrchestratorMode.PRIORITY_STICKY,
                null,
                List.of(TimeframeCode.H1, TimeframeCode.M15),
                List.of(new OrchestratorConditionConfig(
                        IndicatorCode.MACD, Map.of(), "macd", ComparisonOperator.LT,
                        OrchestratorRightOperandType.THRESHOLD, BigDecimal.ZERO, null, Map.of(), null, 1,
                        OrchestratorActionType.ACTIVATE
                ))
        );
        AlgotradingRuntimeConfig updated = new AlgotradingRuntimeConfig(
                initial.algotradingId(),
                initial.brokerClientId(),
                initial.instrumentPairId(),
                initial.symbol(),
                TimeframeCode.M15,
                initial.directionMode(),
                initial.exitMode(),
                initial.sizingMode(),
                new BigDecimal("2.5"),
                initial.tickSize(),
                initial.stepSize(),
                initial.minOrderQty(),
                initial.maxOrderQty(),
                initial.minNotionalValue(),
                5,
                initial.indicators(),
                updatedOrchestrator
        );
        when(runtimeConfigPort.loadConfig(7L)).thenReturn(Optional.of(updated));

        manager.handleControlEvent(controlEvent(7L, BotControlCommand.RELOAD_PARAMS));

        Awaitility.await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
            verify(runtimeConfigPort).loadConfig(7L);
            verify(configValidator).validate(updated);
            verify(broker).setLeverage(11L, 19L, SYMBOL, 5);
            verify(persistence).loadLatestExecutedSignalDirection(7L, TimeframeCode.M15);
        });

        clearInvocations(persistence);
        manager.dispatchCandle(candle(19L, TimeframeCode.M15, true));
        Awaitility.await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                verify(persistence).loadOpenPosition(11L, 19L));
    }

    @Test
    void stopPreventsLateStartupRetryFromCreatingWorkers() throws InterruptedException {
        AlgotradingRuntimeConfig config = config(7L, 11L, 19L, TimeframeCode.M1);
        manager = new AlgotradingWorkerManager(runtimeConfigPort, configValidator, marketHistoryPort,
                broker, persistence, positionSizer, signalEvaluator, indicatorRegistry, 10L);
        CountDownLatch retryEntered = new CountDownLatch(1);
        CountDownLatch releaseRetry = new CountDownLatch(1);
        when(runtimeConfigPort.loadActiveConfigs())
                .thenThrow(new ResourceAccessException("portal-api starting"))
                .thenAnswer(invocation -> {
                    retryEntered.countDown();
                    releaseRetry.await(2, TimeUnit.SECONDS);
                    return List.of(config);
                });

        manager.start();
        org.junit.jupiter.api.Assertions.assertTrue(retryEntered.await(2, TimeUnit.SECONDS));

        manager.stop();
        releaseRetry.countDown();

        Awaitility.await().during(Duration.ofMillis(100)).atMost(Duration.ofSeconds(1)).untilAsserted(() -> {
            org.assertj.core.api.Assertions.assertThat(manager.isRunning()).isFalse();
            verify(configValidator, never()).validate(any());
            verify(persistence, never()).loadLatestExecutedSignalDirection(anyLong());
        });
    }

    private void awaitLatestSignalLoads(int count) {
        Awaitility.await().atMost(Duration.ofSeconds(2)).untilAsserted(() ->
                verify(persistence, times(count)).loadLatestExecutedSignalDirection(anyLong()));
    }

    private static AlgotradingRuntimeConfig config(long algotradingId, long brokerClientId,
                                                   long instrumentPairId, TimeframeCode timeframeCode) {
        return Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "algotradingId"), algotradingId)
                .set(Select.field(AlgotradingRuntimeConfig.class, "brokerClientId"), brokerClientId)
                .set(Select.field(AlgotradingRuntimeConfig.class, "instrumentPairId"), instrumentPairId)
                .set(Select.field(AlgotradingRuntimeConfig.class, "symbol"), SYMBOL)
                .set(Select.field(AlgotradingRuntimeConfig.class, "timeframeCode"), timeframeCode)
                .set(Select.field(AlgotradingRuntimeConfig.class, "directionMode"), DirectionMode.BOTH)
                .set(Select.field(AlgotradingRuntimeConfig.class, "exitMode"), ExitMode.HYBRID)
                .set(Select.field(AlgotradingRuntimeConfig.class, "sizingMode"), SizingMode.FIXED_VOLUME)
                .set(Select.field(AlgotradingRuntimeConfig.class, "orderVolume"), BigDecimal.ONE)
                .set(Select.field(AlgotradingRuntimeConfig.class, "tickSize"), BigDecimal.ONE)
                .set(Select.field(AlgotradingRuntimeConfig.class, "stepSize"), BigDecimal.ONE)
                .set(Select.field(AlgotradingRuntimeConfig.class, "indicators"), List.of())
                .set(Select.field(AlgotradingRuntimeConfig.class, "orchestrator"), null)
                .create();
    }

    private static BotControlEvent controlEvent(long algotradingId, BotControlCommand command) {
        return Instancio.of(BotControlEvent.class)
                .set(Select.field(BotControlEvent.class, "algotradingId"), algotradingId)
                .set(Select.field(BotControlEvent.class, "command"), command)
                .create();
    }

    private static TickEvent tick(long instrumentPairId) {
        return Instancio.of(TickEvent.class)
                .set(Select.field(TickEvent.class, "instrumentPairId"), instrumentPairId)
                .set(Select.field(TickEvent.class, "lastPrice"), BigDecimal.ONE)
                .set(Select.field(TickEvent.class, "timestamp"), Instant.parse("2025-01-01T10:00:00Z"))
                .create();
    }

    private static TickEvent tickWithPrice(long instrumentPairId, double price) {
        return Instancio.of(TickEvent.class)
                .set(Select.field(TickEvent.class, "instrumentPairId"), instrumentPairId)
                .set(Select.field(TickEvent.class, "lastPrice"), BigDecimal.valueOf(price))
                .set(Select.field(TickEvent.class, "timestamp"), Instant.parse("2025-01-01T10:00:00Z"))
                .create();
    }

    private static SignalEvaluationResult evaluation() {
        return Instancio.of(SignalEvaluationResult.class)
                .set(Select.field(SignalEvaluationResult.class, "actions"), List.of())
                .set(Select.field(SignalEvaluationResult.class, "resolvedDirectionMask"), DirectionBitMask.empty())
                .set(Select.field(SignalEvaluationResult.class, "indicatorSnapshot"), Map.of())
                .create();
    }

    private static CandleEvent candle(long instrumentPairId, TimeframeCode timeframeCode, boolean closed) {
        return Instancio.of(CandleEvent.class)
                .set(Select.field(CandleEvent.class, "instrumentPairId"), instrumentPairId)
                .set(Select.field(CandleEvent.class, "timeframeCode"), timeframeCode)
                .set(Select.field(CandleEvent.class, "openTime"), Instant.parse("2025-01-01T10:00:00Z"))
                .set(Select.field(CandleEvent.class, "closeTime"), Instant.parse("2025-01-01T10:01:00Z"))
                .set(Select.field(CandleEvent.class, "open"), BigDecimal.ONE)
                .set(Select.field(CandleEvent.class, "high"), BigDecimal.TEN)
                .set(Select.field(CandleEvent.class, "low"), BigDecimal.ZERO)
                .set(Select.field(CandleEvent.class, "close"), BigDecimal.ONE)
                .set(Select.field(CandleEvent.class, "volume"), BigDecimal.ONE)
                .set(Select.field(CandleEvent.class, "closed"), closed)
                .create();
    }
}
