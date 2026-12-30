package rv.trading.strategy.engine.core.worker;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.ta4j.core.BarSeries;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.OrchestratorConditionConfig;
import rv.trading.strategy.contracts.dto.internal.OrchestratorRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.contracts.enums.SignalStatus;
import rv.trading.strategy.contracts.enums.SignalType;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.contracts.event.TickEvent;
import rv.trading.strategy.engine.core.indicator.DirectionBitMask;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;
import rv.trading.strategy.engine.core.indicator.TrailingStopIndicator;
import rv.trading.strategy.engine.core.port.execution.AmendStopLossCommand;
import rv.trading.strategy.engine.core.port.execution.BrokerErrorReason;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionException;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import rv.trading.strategy.engine.core.port.execution.PlaceOrderCommand;
import rv.trading.strategy.engine.core.port.history.MarketHistoryPort;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import rv.trading.strategy.engine.core.signal.OrchestratorConditionEvaluator;
import rv.trading.strategy.engine.core.signal.SignalBitMaskEvaluator;
import rv.trading.strategy.engine.core.signal.SignalEvaluationContext;
import rv.trading.strategy.engine.core.signal.SignalEvaluationResult;
import rv.trading.strategy.engine.core.signal.StrategyConfigValidator;
import rv.trading.strategy.engine.core.sizing.PositionSizer;
import rv.trading.strategy.engine.core.validation.TradingEngineBusinessError;
import rv.trading.strategy.engine.persistence.entity.OrderEntity;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;
import rv.trading.strategy.engine.persistence.entity.SignalEntity;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.params.provider.Arguments;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;

@ExtendWith(MockitoExtension.class)
class AlgotradingWorkerTest {

    private static final String SYMBOL = "BTCUSD";
    private static final String ALIAS_STOP = "stop";
    private static final String EXCHANGE_STOP_ORDER_ID = "exchange-stop-order";
    private static final String FAILURE_MESSAGE = "invalid strategy configuration";
    private static final BigDecimal ENTRY_PRICE = new BigDecimal("100");
    private static final BigDecimal QUANTITY = new BigDecimal("2.5");

    @Mock
    private StrategyConfigValidator configValidator;

    @Mock
    private MarketHistoryPort marketHistoryPort;

    @Mock
    private BrokerExecutionPort broker;

    @Mock
    private RuntimeConfigPort runtimeConfigPort;

    @Mock
    private WorkerPersistenceService persistence;

    @Mock
    private PositionSizer positionSizer;

    @Mock
    private SignalBitMaskEvaluator signalEvaluator;

    @Mock
    private IndicatorRegistry indicatorRegistry;

    @Mock
    private TrailingStopIndicator trailingStop;

    private AlgotradingWorker worker;
    private AlgotradingRuntimeConfig config;

    @BeforeEach
    void setUp() {
        config = config(ExitMode.SIGNAL_MARKET);
        worker = new AlgotradingWorker();
        worker.initialize(config, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
    }

    private void stubSignalPersistence() {
        when(persistence.saveDetectedSignal(any())).thenAnswer(invocation -> {
            SignalEntity signal = invocation.getArgument(0, SignalEntity.class);
            signal.setId(91L);
            signal.setStatus(SignalStatus.DETECTED);
            return signal;
        });
        lenient().when(persistence.updateSignalStatus(any(), any(), any())).thenAnswer(invocation -> {
            SignalEntity signal = invocation.getArgument(0, SignalEntity.class);
            signal.setStatus(invocation.getArgument(1, SignalStatus.class));
            signal.setErrorMessage(invocation.getArgument(2, String.class));
            return signal;
        });
    }

    private void stubOrderPersistence() {
        doAnswer(invocation -> invocation.getArgument(0)).when(persistence).saveOrder(any());
    }

    private void stubPositionPersistence() {
        Map<Long, PositionEntity> savedPositions = new HashMap<>();
        doAnswer(invocation -> {
            PositionEntity position = invocation.getArgument(0, PositionEntity.class);
            if (position.getId() == null) {
                position.setId(52L);
            }
            savedPositions.put(position.getId(), position);
            return position;
        }).when(persistence).savePosition(any());
        lenient().doAnswer(invocation -> Optional.ofNullable(savedPositions.get(invocation.getArgument(0, Long.class))))
                .when(persistence).loadPositionById(any());
    }

    private void stubTrailingIndicator() {
        when(indicatorRegistry.getTrailingStopIndicator(IndicatorCode.SAR.name()))
                .thenReturn(Optional.of(trailingStop));
    }

    @Test
    void warmUpValidatesLoadsHistoryRestoresDirectionAndReportsActiveWithoutSignals() {
        List<CandleEvent> history = List.of(candle(Instant.parse("2025-01-01T10:00:00Z"),
                BigDecimal.valueOf(99), BigDecimal.valueOf(101), BigDecimal.valueOf(98), ENTRY_PRICE));
        when(marketHistoryPort.loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT))
                .thenReturn(history);
        when(persistence.loadLatestExecutedSignalDirection(config.algotradingId()))
                .thenReturn(Optional.of(OrderSide.SELL));
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(), DirectionBitMask.empty()));

        worker.warmUp();
        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        verify(configValidator).validate(config);
        verify(marketHistoryPort).loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT);
        verify(persistence).loadLatestExecutedSignalDirection(config.algotradingId());
        verify(runtimeConfigPort).reportWorkerStatus(config.algotradingId(), AlgotradingStatus.ACTIVE, null);
        verify(persistence, never()).saveDetectedSignal(any());
        ArgumentCaptor<SignalEvaluationContext> context = ArgumentCaptor.forClass(SignalEvaluationContext.class);
        verify(signalEvaluator).evaluate(any(BarSeries.class), eq(config), context.capture());
        assertThat(context.getValue().lastSignalDirection()).contains(OrderSide.SELL);
    }

    @Test
    void skipsExistingSignalWithoutStoppingWorker() {
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_OPEN), DirectionBitMask.of(true, false)));
        when(persistence.signalExists(any())).thenReturn(true);

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        assertThat(worker.isStopped()).isFalse();
        verify(persistence, never()).saveDetectedSignal(any());
        verify(broker, never()).placeOrder(any());
    }

    @Test
    void skipsConcurrentDuplicateSignalWithoutStoppingWorker() {
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_OPEN), DirectionBitMask.of(true, false)));
        when(persistence.signalExists(any())).thenReturn(false, true);
        when(persistence.saveDetectedSignal(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        assertThat(worker.isStopped()).isFalse();
        verify(broker, never()).placeOrder(any());
    }

    @Test
    void doesNotHideUnrelatedSignalPersistenceFailure() {
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_OPEN), DirectionBitMask.of(true, false)));
        when(persistence.saveDetectedSignal(any())).thenThrow(new DataIntegrityViolationException("invalid signal"));

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        assertThat(worker.isStopped()).isTrue();
        verify(runtimeConfigPort).reportWorkerStatus(config.algotradingId(), AlgotradingStatus.ERROR, "invalid signal");
        verify(broker, never()).placeOrder(any());
    }

    @Test
    void openOrderWithOpenReceiptDoesNotCreatePositionOrStopLoss() {
        prepareOpenSignal();
        when(broker.placeOrder(any())).thenReturn(receiptWithStatus(
                "open-market-order", OrderStatus.OPEN, BigDecimal.ZERO, null, BigDecimal.ZERO, null));

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        ArgumentCaptor<OrderEntity> order = ArgumentCaptor.forClass(OrderEntity.class);
        verify(persistence).saveOrder(order.capture());
        assertThat(order.getValue().getOrderType()).isEqualTo(OrderType.MARKET);
        assertThat(order.getValue().getPositionId()).isNull();
        assertThat(order.getValue().getStatus()).isEqualTo(OrderStatus.OPEN);
        assertThat(order.getValue().getFilledQuantity()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(persistence, never()).savePosition(any());
        verify(broker, times(1)).placeOrder(any());
        ArgumentCaptor<SignalEntity> signal = ArgumentCaptor.forClass(SignalEntity.class);
        verify(persistence).saveDetectedSignal(signal.capture());
        assertThat(signal.getValue().getStatus()).isEqualTo(SignalStatus.DETECTED);
    }

    @Test
    void rejectedOpenOrderFailsSignalWithoutCreatingPositionOrStopLoss() {
        prepareOpenSignal();
        when(broker.placeOrder(any())).thenReturn(receiptWithStatus(
                "rejected-market-order", OrderStatus.REJECTED, BigDecimal.ZERO, null,
                BigDecimal.ZERO, FAILURE_MESSAGE));

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        ArgumentCaptor<OrderEntity> order = ArgumentCaptor.forClass(OrderEntity.class);
        verify(persistence).saveOrder(order.capture());
        assertThat(order.getValue().getPositionId()).isNull();
        assertThat(order.getValue().getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(order.getValue().getRejectReason()).isEqualTo(FAILURE_MESSAGE);
        verify(persistence, never()).savePosition(any());
        verify(broker, times(1)).placeOrder(any());
        assertThat(worker.isStopped()).isTrue();
        ArgumentCaptor<SignalEntity> signal = ArgumentCaptor.forClass(SignalEntity.class);
        verify(persistence).updateSignalStatus(signal.capture(), eq(SignalStatus.FAILED),
                eq("Order rejected by broker: " + FAILURE_MESSAGE));
        assertThat(signal.getValue().getStatus()).isEqualTo(SignalStatus.FAILED);
    }

    @Test
    void rejectedOpenOrderForInsufficientFundsKeepsWorkerActiveWithoutCreatingPositionOrStopLoss() {
        prepareOpenSignal();
        when(broker.placeOrder(any())).thenReturn(receiptWithStatus(
                "insufficient-funds-order", OrderStatus.REJECTED, BigDecimal.ZERO, null,
                BigDecimal.ZERO, FAILURE_MESSAGE, true));

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        assertThat(worker.isStopped()).isFalse();
        verify(persistence).saveOrder(any(OrderEntity.class));
        verify(persistence, never()).savePosition(any());
        verify(broker, times(1)).placeOrder(any());
        verify(persistence).updateSignalStatus(any(SignalEntity.class), eq(SignalStatus.IGNORED),
                eq("Insufficient funds: " + FAILURE_MESSAGE));
    }

    @Test
    void closeOrderWithOpenReceiptKeepsPositionOpen() {
        stubSignalPersistence();
        stubOrderPersistence();
        PositionEntity openPosition = position(PositionSide.LONG, new BigDecimal("95"));
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.of(openPosition));
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_CLOSE), DirectionBitMask.empty()));
        when(persistence.loadStopOrder(openPosition.getId())).thenReturn(Optional.empty());
        when(broker.placeOrder(any())).thenReturn(receiptWithStatus(
                "open-close-order", OrderStatus.OPEN, BigDecimal.ZERO, null, BigDecimal.ZERO, null));

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        ArgumentCaptor<OrderEntity> order = ArgumentCaptor.forClass(OrderEntity.class);
        verify(persistence).saveOrder(order.capture());
        assertThat(order.getValue().getOrderType()).isEqualTo(OrderType.MARKET);
        assertThat(order.getValue().getPositionId()).isEqualTo(openPosition.getId());
        assertThat(order.getValue().getStatus()).isEqualTo(OrderStatus.OPEN);
        assertThat(openPosition.getStatus()).isEqualTo(PositionStatus.OPEN);
        verify(persistence, never()).savePosition(any());
        ArgumentCaptor<SignalEntity> signal = ArgumentCaptor.forClass(SignalEntity.class);
        verify(persistence).saveDetectedSignal(signal.capture());
        assertThat(signal.getValue().getStatus()).isEqualTo(SignalStatus.DETECTED);
    }

    @Test
    void ensureStopLossPlacesProtectiveOrderOnceForDeferredOpenPosition() {
        stubOrderPersistence();
        stubPositionPersistence();
        AlgotradingRuntimeConfig hybridConfig = config(ExitMode.HYBRID);
        worker.initialize(hybridConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
        PositionEntity openPosition = position(PositionSide.LONG, null);
        when(persistence.loadPositionById(openPosition.getId())).thenReturn(Optional.of(openPosition));
        OrderEntity existingStop = Instancio.create(OrderEntity.class);
        when(persistence.loadStopOrder(openPosition.getId()))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(existingStop));
        stubTrailingIndicator();
        when(trailingStop.calculateStopLoss(any(BarSeries.class), eq(PositionSide.LONG), any()))
                .thenReturn(Optional.of(new BigDecimal("95.26")));
        when(broker.placeOrder(any())).thenReturn(receipt("stop-order", BigDecimal.ZERO, null, BigDecimal.ZERO));

        worker.ensureStopLossForPosition(openPosition.getId());
        worker.ensureStopLossForPosition(openPosition.getId());

        ArgumentCaptor<PlaceOrderCommand> command = ArgumentCaptor.forClass(PlaceOrderCommand.class);
        verify(broker).placeOrder(command.capture());
        assertThat(command.getValue().orderType()).isEqualTo(OrderType.STOP);
        assertThat(command.getValue().quantity()).isEqualByComparingTo(QUANTITY);
        assertThat(command.getValue().stopPrice()).isEqualByComparingTo("95.2");
        verify(persistence, times(1)).saveOrder(any(OrderEntity.class));
    }

    private void prepareOpenSignal() {
        stubSignalPersistence();
        stubOrderPersistence();
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(persistence.hasActiveOrders(config.brokerClientId(), config.instrumentPairId())).thenReturn(false);
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_OPEN), DirectionBitMask.of(true, false)));
        when(positionSizer.calculateQuantity(eq(config), any(BarSeries.class), eq(PositionSide.LONG), any()))
                .thenReturn(QUANTITY);
    }

    @Test
    void firstTickCatchesUpHistoryWhenWarmUpInitiallyLoadsNoCandles() {
        List<CandleEvent> history = List.of(candle(Instant.parse("2025-01-01T10:00:00Z"),
                new BigDecimal("99"), new BigDecimal("101"), new BigDecimal("98"), ENTRY_PRICE));
        doReturn(List.of())
                .doReturn(history)
                .when(marketHistoryPort)
                .loadRecentCandles(
                        config.instrumentPairId(), config.timeframeCode(),
                        BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT);
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(), DirectionBitMask.empty()));

        worker.warmUp();
        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), new BigDecimal("102")));

        verify(marketHistoryPort, times(2)).loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT);
        ArgumentCaptor<BarSeries> series = ArgumentCaptor.forClass(BarSeries.class);
        verify(signalEvaluator).evaluate(series.capture(), eq(config), any(SignalEvaluationContext.class));
        assertThat(series.getValue().getBarCount()).isEqualTo(2);
        assertThat(series.getValue().getBar(0).getClosePrice().doubleValue()).isEqualTo(100.0);
        assertThat(series.getValue().getLastBar().getClosePrice().doubleValue()).isEqualTo(102.0);
    }

    @Test
    void warmUpReportsErrorAndStopsWhenConfigurationValidationFails() {
        doThrow(new IllegalArgumentException(FAILURE_MESSAGE)).when(configValidator).validate(config);

        worker.warmUp();

        assertThat(worker.isStopped()).isTrue();
        verify(marketHistoryPort, never()).loadRecentCandles(anyLong(), any(), anyInt());
        verify(runtimeConfigPort).reportWorkerStatus(
                config.algotradingId(), AlgotradingStatus.ERROR, FAILURE_MESSAGE);
    }

    @Test
    void accountWideOpenPositionIgnoresNewEntryWithoutBrokerOrder() {
        stubSignalPersistence();
        PositionEntity openPosition = position(PositionSide.SHORT, new BigDecimal("95"));
        doReturn(Optional.empty()).doReturn(Optional.of(openPosition)).when(persistence)
                .loadOpenPosition(config.brokerClientId(), config.instrumentPairId());
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_OPEN), DirectionBitMask.of(true, false)));

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        verify(persistence).updateSignalStatus(any(SignalEntity.class), eq(SignalStatus.IGNORED), eq(null));
        verify(broker, never()).placeOrder(any());
    }

    @Test
    void accountWideActiveOrderIgnoresNewEntryWithoutBrokerOrder() {
        stubSignalPersistence();
        doReturn(Optional.empty()).doReturn(Optional.empty()).when(persistence)
                .loadOpenPosition(config.brokerClientId(), config.instrumentPairId());
        when(persistence.hasActiveOrders(config.brokerClientId(), config.instrumentPairId())).thenReturn(true);
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.SELL_OPEN), DirectionBitMask.of(false, true)));

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        verify(persistence).updateSignalStatus(any(SignalEntity.class), eq(SignalStatus.IGNORED), eq(null));
        verify(broker, never()).placeOrder(any());
    }

    @Test
    void closeAndReversalCancelsLongStopClosesLongThenOpensShortWithStop() {
        stubSignalPersistence();
        stubOrderPersistence();
        stubPositionPersistence();
        stubTrailingIndicator();
        AlgotradingRuntimeConfig hybridConfig = config(ExitMode.HYBRID);
        worker.initialize(hybridConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
        PositionEntity longPosition = position(PositionSide.LONG, new BigDecimal("95"));
        longPosition.setTotalCommission(BigDecimal.ZERO);
        OrderEntity existingStop = Instancio.create(OrderEntity.class);
        existingStop.setId(38L);
        existingStop.setExternalOrderId(EXCHANGE_STOP_ORDER_ID);
        doReturn(Optional.of(longPosition)).doReturn(Optional.of(longPosition)).doReturn(Optional.empty())
                .when(persistence).loadOpenPosition(hybridConfig.brokerClientId(), hybridConfig.instrumentPairId());
        when(persistence.loadStopOrder(longPosition.getId())).thenReturn(Optional.of(existingStop));
        when(persistence.hasActiveOrders(hybridConfig.brokerClientId(), hybridConfig.instrumentPairId()))
                .thenReturn(false);
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(hybridConfig), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_CLOSE, SignalType.SELL_OPEN),
                        DirectionBitMask.of(false, true)));
        when(positionSizer.calculateQuantity(eq(hybridConfig), any(BarSeries.class), eq(PositionSide.SHORT), any()))
                .thenReturn(QUANTITY);
        when(trailingStop.calculateStopLoss(any(BarSeries.class), eq(PositionSide.SHORT), any()))
                .thenReturn(Optional.of(new BigDecimal("110.04")));
        doReturn(receipt("close-order", new BigDecimal("2.5"), new BigDecimal("110"), new BigDecimal("0.5")))
                .doReturn(receipt("open-order", QUANTITY, new BigDecimal("90"), new BigDecimal("0.2")))
                .doReturn(receipt("stop-order", BigDecimal.ZERO, null, BigDecimal.ZERO))
                .when(broker).placeOrder(any());

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), new BigDecimal("110")));

        ArgumentCaptor<PlaceOrderCommand> commands = ArgumentCaptor.forClass(PlaceOrderCommand.class);
        verify(broker, times(3)).placeOrder(commands.capture());
        assertThat(commands.getAllValues()).extracting(PlaceOrderCommand::orderType)
                .containsExactly(OrderType.MARKET, OrderType.MARKET, OrderType.STOP);
        assertThat(commands.getAllValues().get(0).side()).isEqualTo(OrderSide.SELL);
        assertThat(commands.getAllValues().get(0).reduceOnly()).isTrue();
        assertThat(commands.getAllValues().get(1).side()).isEqualTo(OrderSide.SELL);
        assertThat(commands.getAllValues().get(2).side()).isEqualTo(OrderSide.BUY);
        assertThat(commands.getAllValues().get(2).stopPrice()).isEqualByComparingTo("110.1");
        verify(broker).cancelOrder(hybridConfig.brokerClientId(), hybridConfig.instrumentPairId(),
                EXCHANGE_STOP_ORDER_ID);
        assertThat(longPosition.getStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(longPosition.getTotalCommission()).isEqualByComparingTo("0.5");
        assertThat(longPosition.getRealizedPnl()).isEqualByComparingTo("24.5");
        ArgumentCaptor<PositionEntity> savedPositions = ArgumentCaptor.forClass(PositionEntity.class);
        verify(persistence, times(3)).savePosition(savedPositions.capture());
        assertThat(savedPositions.getAllValues().get(2).getSide()).isEqualTo(PositionSide.SHORT);
        assertThat(savedPositions.getAllValues().get(2).getAlgotradingId()).isEqualTo(hybridConfig.algotradingId());
        assertThat(savedPositions.getAllValues().get(2).getCurrentStopLoss()).isEqualByComparingTo("110.1");
        verify(persistence).updateSignalStatus(any(SignalEntity.class), eq(SignalStatus.EXECUTED), eq(null));
    }

    @Test
    void closePositionSubtractsEntryAndExitCommissionFromRealizedPnl() {
        stubSignalPersistence();
        stubOrderPersistence();
        stubPositionPersistence();
        PositionEntity longPosition = position(PositionSide.LONG, null);
        longPosition.setTotalCommission(new BigDecimal("0.3"));
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.of(longPosition));
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_CLOSE), DirectionBitMask.empty()));
        when(broker.placeOrder(any()))
                .thenReturn(receipt("close-order", QUANTITY, new BigDecimal("110"), new BigDecimal("0.5")));

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), new BigDecimal("110")));

        assertThat(longPosition.getStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(longPosition.getTotalCommission()).isEqualByComparingTo("0.8");
        assertThat(longPosition.getRealizedPnl()).isEqualByComparingTo("24.2");
    }

    @Test
    void closePositionFromFilledStopSubtractsEntryAndExitCommissionFromRealizedPnl() {
        stubSignalPersistence();
        stubOrderPersistence();
        stubPositionPersistence();
        AlgotradingRuntimeConfig hybridConfig = config(ExitMode.HYBRID);
        worker.initialize(hybridConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
        PositionEntity longPosition = position(PositionSide.LONG, new BigDecimal("95"));
        longPosition.setTotalCommission(new BigDecimal("0.2"));
        persistence.savePosition(longPosition);
        OrderEntity existingStop = Instancio.create(OrderEntity.class);
        existingStop.setId(38L);
        existingStop.setExternalOrderId(EXCHANGE_STOP_ORDER_ID);
        when(persistence.loadOpenPosition(hybridConfig.brokerClientId(), hybridConfig.instrumentPairId()))
                .thenReturn(Optional.of(longPosition));
        when(persistence.loadStopOrder(longPosition.getId())).thenReturn(Optional.of(existingStop));
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(hybridConfig), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_CLOSE), DirectionBitMask.empty()));
        when(broker.fetchOrderReceipt(hybridConfig.brokerClientId(), hybridConfig.instrumentPairId(), SYMBOL,
                EXCHANGE_STOP_ORDER_ID)).thenReturn(Optional.of(
                receipt(EXCHANGE_STOP_ORDER_ID, QUANTITY, new BigDecimal("110"), new BigDecimal("0.4"))));

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), new BigDecimal("110")));

        assertThat(longPosition.getStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(longPosition.getTotalCommission()).isEqualByComparingTo("0.6");
        assertThat(longPosition.getRealizedPnl()).isEqualByComparingTo("24.4");
    }

    @Test
    void candleCloseAmendsLongStopOnlyWhenRoundedStopMovesFavorablyAndRemainsBelowClose() {
        stubTrailingIndicator();
        AlgotradingRuntimeConfig hybridConfig = config(ExitMode.HYBRID);
        worker.initialize(hybridConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
        PositionEntity longPosition = position(PositionSide.LONG, new BigDecimal("95.0"));
        OrderEntity stopOrder = Instancio.create(OrderEntity.class);
        when(persistence.loadOpenPosition(hybridConfig.brokerClientId(), hybridConfig.instrumentPairId()))
                .thenReturn(Optional.of(longPosition));
        when(persistence.loadStopOrder(longPosition.getId())).thenReturn(Optional.of(stopOrder));
        when(trailingStop.calculateStopLoss(any(BarSeries.class), eq(PositionSide.LONG), any()))
                .thenReturn(Optional.of(new BigDecimal("95.26")));

        worker.onCandleClosed(candle(Instant.parse("2025-01-01T10:00:00Z"),
                new BigDecimal("100"), new BigDecimal("101"), new BigDecimal("94"),
                new BigDecimal("100")));

        ArgumentCaptor<AmendStopLossCommand> amend = ArgumentCaptor.forClass(AmendStopLossCommand.class);
        verify(broker).amendStopLoss(amend.capture());
        assertThat(amend.getValue().newStopPrice()).isEqualByComparingTo("95.2");
        assertThat(longPosition.getCurrentStopLoss()).isEqualByComparingTo("95.2");
        assertThat(stopOrder.getStopPrice()).isEqualByComparingTo("95.2");
    }

    @Test
    void candleCloseAmendsShortStopOnlyWhenRoundedStopMovesFavorablyAndRemainsAboveClose() {
        stubTrailingIndicator();
        AlgotradingRuntimeConfig hybridConfig = config(ExitMode.HYBRID);
        worker.initialize(hybridConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
        PositionEntity shortPosition = position(PositionSide.SHORT, new BigDecimal("105.0"));
        OrderEntity stopOrder = Instancio.create(OrderEntity.class);
        when(persistence.loadOpenPosition(hybridConfig.brokerClientId(), hybridConfig.instrumentPairId()))
                .thenReturn(Optional.of(shortPosition));
        when(persistence.loadStopOrder(shortPosition.getId())).thenReturn(Optional.of(stopOrder));
        when(trailingStop.calculateStopLoss(any(BarSeries.class), eq(PositionSide.SHORT), any()))
                .thenReturn(Optional.of(new BigDecimal("104.74")));

        worker.onCandleClosed(candle(Instant.parse("2025-01-01T10:00:00Z"),
                new BigDecimal("100"), new BigDecimal("106"), new BigDecimal("99"),
                new BigDecimal("100")));

        ArgumentCaptor<AmendStopLossCommand> amend = ArgumentCaptor.forClass(AmendStopLossCommand.class);
        verify(broker).amendStopLoss(amend.capture());
        assertThat(amend.getValue().newStopPrice()).isEqualByComparingTo("104.8");
        assertThat(shortPosition.getCurrentStopLoss()).isEqualByComparingTo("104.8");
        assertThat(stopOrder.getStopPrice()).isEqualByComparingTo("104.8");
    }

    @Test
    void candleCloseDoesNotAmendStopWhenItMovesAgainstPositionOrCrossesMarket() {
        stubTrailingIndicator();
        AlgotradingRuntimeConfig hybridConfig = config(ExitMode.HYBRID);
        worker.initialize(hybridConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
        PositionEntity longPosition = position(PositionSide.LONG, new BigDecimal("95"));
        when(persistence.loadOpenPosition(hybridConfig.brokerClientId(), hybridConfig.instrumentPairId()))
                .thenReturn(Optional.of(longPosition));
        when(trailingStop.calculateStopLoss(any(BarSeries.class), eq(PositionSide.LONG), any()))
                .thenReturn(Optional.of(new BigDecimal("94")));

        worker.onCandleClosed(candle(Instant.parse("2025-01-01T10:00:00Z"), ENTRY_PRICE,
                new BigDecimal("102"), new BigDecimal("93"), ENTRY_PRICE));

        verify(broker, never()).amendStopLoss(any());

        when(trailingStop.calculateStopLoss(any(BarSeries.class), eq(PositionSide.LONG), any()))
                .thenReturn(Optional.of(new BigDecimal("101")));
        worker.onCandleClosed(candle(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE,
                new BigDecimal("102"), new BigDecimal("93"), ENTRY_PRICE));

        verify(broker, never()).amendStopLoss(any());
    }

    @Test
    void executedActionDirectionMemoryUsesBullishOrBearishMarketDirection() {
        stubSignalPersistence();
        stubPositionPersistence();
        doReturn(Optional.empty()).doReturn(Optional.empty()).doReturn(Optional.empty()).when(persistence)
                .loadOpenPosition(config.brokerClientId(), config.instrumentPairId());
        when(persistence.hasActiveOrders(config.brokerClientId(), config.instrumentPairId())).thenReturn(false);
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_OPEN), DirectionBitMask.of(true, false)))
                .thenReturn(evaluation(List.of(), DirectionBitMask.empty()));
        when(positionSizer.calculateQuantity(eq(config), any(BarSeries.class), eq(PositionSide.LONG), any()))
                .thenReturn(QUANTITY);
        when(broker.placeOrder(any())).thenReturn(receipt("open-order", QUANTITY, ENTRY_PRICE, BigDecimal.ZERO));

        worker.onTick(tick(Instant.parse("2025-01-01T10:00:00Z"), ENTRY_PRICE));
        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        ArgumentCaptor<SignalEvaluationContext> context = ArgumentCaptor.forClass(SignalEvaluationContext.class);
        verify(signalEvaluator, times(2)).evaluate(any(BarSeries.class), eq(config), context.capture());
        assertThat(context.getAllValues().get(1).lastSignalDirection()).contains(OrderSide.BUY);
    }

    @ParameterizedTest
    @MethodSource("closeSignalDirections")
    void closeSignalDirectionMemoryTracksTheMarketSignal(SignalType closeAction, PositionSide positionSide,
                                                         OrderSide expectedDirection) {
        stubSignalPersistence();
        stubOrderPersistence();
        PositionEntity openPosition = position(positionSide, new BigDecimal("95"));
        doReturn(Optional.of(openPosition)).doReturn(Optional.of(openPosition)).doReturn(Optional.empty())
                .when(persistence).loadOpenPosition(config.brokerClientId(), config.instrumentPairId());
        when(persistence.loadStopOrder(openPosition.getId())).thenReturn(Optional.empty());
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(closeAction), DirectionBitMask.empty()))
                .thenReturn(evaluation(List.of(), DirectionBitMask.empty()));
        when(broker.placeOrder(any())).thenReturn(receipt("close-order", QUANTITY, ENTRY_PRICE, BigDecimal.ZERO));

        worker.onTick(tick(Instant.parse("2025-01-01T10:00:00Z"), ENTRY_PRICE));
        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        ArgumentCaptor<SignalEvaluationContext> context = ArgumentCaptor.forClass(SignalEvaluationContext.class);
        verify(signalEvaluator, times(2)).evaluate(any(BarSeries.class), eq(config), context.capture());
        assertThat(context.getAllValues().get(1).lastSignalDirection()).contains(expectedDirection);
    }

    @Test
    void emptyActionsWithoutPositionRefreshDirectionFromResolvedMask() {
        when(marketHistoryPort.loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT))
                .thenReturn(List.of());
        when(persistence.loadLatestExecutedSignalDirection(config.algotradingId()))
                .thenReturn(Optional.of(OrderSide.SELL));
        doReturn(Optional.empty()).doReturn(Optional.empty()).when(persistence)
                .loadOpenPosition(config.brokerClientId(), config.instrumentPairId());
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(), DirectionBitMask.of(true, false)))
                .thenReturn(evaluation(List.of(), DirectionBitMask.empty()));

        worker.warmUp();
        worker.onTick(tick(Instant.parse("2025-01-01T10:00:00Z"), ENTRY_PRICE));
        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        ArgumentCaptor<SignalEvaluationContext> context = ArgumentCaptor.forClass(SignalEvaluationContext.class);
        verify(signalEvaluator, times(2)).evaluate(any(BarSeries.class), eq(config), context.capture());
        assertThat(context.getAllValues().get(1).lastSignalDirection()).contains(OrderSide.BUY);
    }

    @Test
    void warmUpKeepsWorkerActiveWithPendingHistoryWhenMarketHistoryThrowsResourceAccessExceptionAndCatchesUpOnTick() {
        CandleEvent historyCandle = candle(Instant.parse("2025-01-01T09:59:00Z"),
                BigDecimal.valueOf(99), BigDecimal.valueOf(101), BigDecimal.valueOf(98), ENTRY_PRICE);
        when(marketHistoryPort.loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT))
                .thenThrow(new ResourceAccessException("market-collector restarting"))
                .thenReturn(List.of(historyCandle));
        when(persistence.loadLatestExecutedSignalDirection(config.algotradingId()))
                .thenReturn(Optional.empty());
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(), DirectionBitMask.empty()));

        worker.warmUp();

        assertThat(worker.isStopped()).isFalse();
        assertThat(worker.isHistoryPending()).isTrue();
        verify(runtimeConfigPort).reportWorkerStatus(config.algotradingId(), AlgotradingStatus.ACTIVE, null);
        verify(runtimeConfigPort, never()).reportWorkerStatus(eq(config.algotradingId()), eq(AlgotradingStatus.ERROR), any());

        worker.onTick(tick(Instant.parse("2025-01-01T10:00:00Z"), ENTRY_PRICE));

        assertThat(worker.isStopped()).isFalse();
        assertThat(worker.isHistoryPending()).isFalse();
        verify(marketHistoryPort, times(2)).loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT);
    }

    @Test
    void catchUpHistoryRespectsCooldownOnRepeatedTransientFailures() {
        Instant baseTime = Instant.parse("2025-01-01T10:00:00Z");
        MutableClock clock = new MutableClock(baseTime);
        worker = new AlgotradingWorker(clock);
        worker.initialize(config, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
        when(marketHistoryPort.loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT))
                .thenThrow(new ResourceAccessException("market-collector unavailable"));
        when(persistence.loadLatestExecutedSignalDirection(config.algotradingId()))
                .thenReturn(Optional.empty());
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(), DirectionBitMask.empty()));

        worker.warmUp();
        worker.onTick(tick(baseTime, ENTRY_PRICE));
        clock.advance(Duration.ofSeconds(5));
        worker.onTick(tick(baseTime.plusSeconds(5), ENTRY_PRICE));
        clock.advance(Duration.ofSeconds(6));
        worker.onTick(tick(baseTime.plusSeconds(11), ENTRY_PRICE));

        assertThat(worker.isStopped()).isFalse();
        assertThat(worker.isHistoryPending()).isTrue();
        verify(marketHistoryPort, times(3)).loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT);
    }

    @Test
    void warmUpDoesNotThrowWhenValidationFailsAndErrorStatusReportIsUnreachable() {
        doThrow(new IllegalStateException(FAILURE_MESSAGE)).when(configValidator).validate(config);
        doThrow(new ResourceAccessException("portal-api unreachable"))
                .when(runtimeConfigPort).reportWorkerStatus(config.algotradingId(), AlgotradingStatus.ERROR, FAILURE_MESSAGE);

        worker.warmUp();

        assertThat(worker.isStopped()).isTrue();
        verify(runtimeConfigPort).reportWorkerStatus(config.algotradingId(), AlgotradingStatus.ERROR, FAILURE_MESSAGE);
    }

    @Test
    void warmUpKeepsWorkerActiveWhenReportingStatusThrowsResourceAccessException() {
        when(marketHistoryPort.loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT))
                .thenReturn(List.of());
        when(persistence.loadLatestExecutedSignalDirection(config.algotradingId()))
                .thenReturn(Optional.empty());
        doThrow(new ResourceAccessException("portal-api restarting"))
                .when(runtimeConfigPort).reportWorkerStatus(config.algotradingId(), AlgotradingStatus.ACTIVE, null);

        worker.warmUp();

        assertThat(worker.isStopped()).isFalse();
        verify(runtimeConfigPort, never()).reportWorkerStatus(eq(config.algotradingId()), eq(AlgotradingStatus.ERROR), any());
    }

    @Test
    void onCandleClosedKeepsWorkerActiveWhenAmendStopLossThrowsResourceAccessException() {
        config = config(ExitMode.TRAILING_STOP);
        worker.initialize(config, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
        stubTrailingIndicator();
        PositionEntity openPosition = position(PositionSide.LONG, new BigDecimal("95"));
        OrderEntity stopOrder = Instancio.of(OrderEntity.class)
                .set(Select.field(OrderEntity.class, "positionId"), openPosition.getId())
                .set(Select.field(OrderEntity.class, "externalOrderId"), EXCHANGE_STOP_ORDER_ID)
                .set(Select.field(OrderEntity.class, "stopPrice"), new BigDecimal("95"))
                .create();
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.of(openPosition));
        when(persistence.loadStopOrder(openPosition.getId())).thenReturn(Optional.of(stopOrder));
        when(trailingStop.calculateStopLoss(any(BarSeries.class), eq(PositionSide.LONG), any()))
                .thenReturn(Optional.of(new BigDecimal("98")));
        doThrow(new ResourceAccessException("broker timeout"))
                .when(broker).amendStopLoss(any(AmendStopLossCommand.class));

        worker.onCandleClosed(candle(Instant.parse("2025-01-01T10:01:00Z"),
                BigDecimal.valueOf(99), BigDecimal.valueOf(102), BigDecimal.valueOf(98), BigDecimal.valueOf(101)));

        assertThat(worker.isStopped()).isFalse();
        verify(runtimeConfigPort, never()).reportWorkerStatus(eq(config.algotradingId()), eq(AlgotradingStatus.ERROR), any());
    }

    @Test
    void onTickSkipsSignalEvaluationWhenOpenPositionExistsInTrailingStopMode() {
        config = config(ExitMode.TRAILING_STOP);
        worker = new AlgotradingWorker();
        worker.initialize(config, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.of(position(PositionSide.LONG, new BigDecimal("95"))));

        worker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        verify(signalEvaluator, never()).evaluate(any(BarSeries.class), any(), any());
    }

    @Test
    void ensureStopLossForPositionKeepsWorkerActiveWhenBrokerThrowsHttpServerErrorException() {
        config = config(ExitMode.HYBRID);
        worker.initialize(config, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
        stubTrailingIndicator();
        PositionEntity openPosition = position(PositionSide.LONG, null);
        when(persistence.loadPositionById(openPosition.getId())).thenReturn(Optional.of(openPosition));
        when(persistence.loadStopOrder(openPosition.getId())).thenReturn(Optional.empty());
        when(trailingStop.calculateStopLoss(any(BarSeries.class), eq(PositionSide.LONG), any()))
                .thenReturn(Optional.of(new BigDecimal("95")));
        when(broker.placeOrder(any()))
                .thenThrow(new HttpServerErrorException(HttpStatus.BAD_GATEWAY, "upstream unavailable"));

        worker.ensureStopLossForPosition(openPosition.getId());

        assertThat(worker.isStopped()).isFalse();
        verify(runtimeConfigPort, never()).reportWorkerStatus(eq(config.algotradingId()), eq(AlgotradingStatus.ERROR), any());
    }

    @Test
    void warmUpKeepsWorkerActiveWhenSetLeverageFailsTransientlyAndRetriesBeforeOpening() {
        when(marketHistoryPort.loadRecentCandles(
                config.instrumentPairId(), config.timeframeCode(), BarSeriesBuffer.DEFAULT_MAXIMUM_BAR_COUNT))
                .thenReturn(List.of());
        when(persistence.loadLatestExecutedSignalDirection(config.algotradingId()))
                .thenReturn(Optional.empty());
        doThrow(new ResourceAccessException("bybit timeout"))
                .doNothing()
                .when(broker).setLeverage(config.brokerClientId(), config.instrumentPairId(), config.symbol(), 1);

        worker.warmUp();

        assertThat(worker.isStopped()).isFalse();
        assertThat(worker.isLeveragePending()).isTrue();
        verify(runtimeConfigPort).reportWorkerStatus(config.algotradingId(), AlgotradingStatus.ACTIVE, null);
        verify(runtimeConfigPort, never()).reportWorkerStatus(eq(config.algotradingId()), eq(AlgotradingStatus.ERROR), any());

        stubSignalPersistence();
        stubPositionPersistence();
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(persistence.hasActiveOrders(config.brokerClientId(), config.instrumentPairId())).thenReturn(false);
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_OPEN), DirectionBitMask.of(true, false)));
        when(positionSizer.calculateQuantity(eq(config), any(BarSeries.class), eq(PositionSide.LONG), any()))
                .thenReturn(QUANTITY);
        when(broker.placeOrder(any())).thenReturn(receipt("open-order", QUANTITY, ENTRY_PRICE, BigDecimal.ZERO));

        worker.onTick(tick(Instant.parse("2025-01-01T10:00:00Z"), ENTRY_PRICE));

        assertThat(worker.isLeveragePending()).isFalse();
        verify(broker, times(2)).setLeverage(config.brokerClientId(), config.instrumentPairId(), config.symbol(), 1);
    }

    @Test
    void onTickReusesDeterministicOpenClientOrderIdOnSameBarRetryAndChangesOnNextBar() {
        stubSignalPersistence();
        stubPositionPersistence();
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(persistence.hasActiveOrders(config.brokerClientId(), config.instrumentPairId())).thenReturn(false);
        when(persistence.findOrderByClientOrderId(any())).thenReturn(Optional.empty());
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_OPEN), DirectionBitMask.of(true, false)));
        when(positionSizer.calculateQuantity(eq(config), any(BarSeries.class), eq(PositionSide.LONG), any()))
                .thenReturn(QUANTITY);
        when(broker.placeOrder(any()))
                .thenThrow(new ResourceAccessException("read timeout"))
                .thenThrow(new ResourceAccessException("read timeout"))
                .thenReturn(receipt("open-order", QUANTITY, ENTRY_PRICE, BigDecimal.ZERO));

        worker.onTick(tick(Instant.parse("2025-01-01T10:00:10Z"), ENTRY_PRICE));
        worker.onTick(tick(Instant.parse("2025-01-01T10:00:40Z"), ENTRY_PRICE));
        worker.onTick(tick(Instant.parse("2025-01-01T10:01:10Z"), ENTRY_PRICE));

        ArgumentCaptor<PlaceOrderCommand> commandCaptor = ArgumentCaptor.forClass(PlaceOrderCommand.class);
        verify(broker, times(3)).placeOrder(commandCaptor.capture());
        List<PlaceOrderCommand> commands = commandCaptor.getAllValues();
        assertThat(commands.get(0).clientOrderId())
                .startsWith(AlgotradingWorker.MARKET_CLIENT_ORDER_PREFIX)
                .hasSize(34)
                .isEqualTo(commands.get(1).clientOrderId())
                .isNotEqualTo(commands.get(2).clientOrderId());
    }

    @Test
    void onTickSkipsDuplicateCloseWhenDeterministicOrderAlreadyExists() {
        stubSignalPersistence();
        PositionEntity openPosition = position(PositionSide.LONG, new BigDecimal("95"));
        String expectedCloseId = DeterministicClientOrderIds.closeClientOrderId(
                config.algotradingId(), openPosition.getId(), OrderSide.SELL);
        OrderEntity existingOrder = Instancio.of(OrderEntity.class)
                .set(Select.field(OrderEntity.class, "clientOrderId"), expectedCloseId)
                .set(Select.field(OrderEntity.class, "status"), OrderStatus.OPEN)
                .create();
        when(persistence.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()))
                .thenReturn(Optional.of(openPosition));
        when(persistence.findOrderByClientOrderId(expectedCloseId)).thenReturn(Optional.of(existingOrder));
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(config), any(SignalEvaluationContext.class)))
                .thenReturn(evaluation(List.of(SignalType.BUY_CLOSE), DirectionBitMask.of(false, true)));

        worker.onTick(tick(Instant.parse("2025-01-01T10:00:10Z"), ENTRY_PRICE));

        verify(broker, never()).placeOrder(any());
    }

    @Test
    void ensureStopLossSkipsDuplicateWhenDeterministicStopOrderAlreadyExists() {
        config = config(ExitMode.HYBRID);
        worker.initialize(config, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
        PositionEntity openPosition = position(PositionSide.LONG, null);
        String expectedStopId = DeterministicClientOrderIds.stopClientOrderId(
                config.algotradingId(), openPosition.getId());
        OrderEntity existingStop = Instancio.of(OrderEntity.class)
                .set(Select.field(OrderEntity.class, "clientOrderId"), expectedStopId)
                .set(Select.field(OrderEntity.class, "status"), OrderStatus.OPEN)
                .create();
        when(persistence.loadPositionById(openPosition.getId())).thenReturn(Optional.of(openPosition));
        when(persistence.loadStopOrder(openPosition.getId())).thenReturn(Optional.empty());
        when(persistence.findOrderByClientOrderId(expectedStopId)).thenReturn(Optional.of(existingStop));

        worker.ensureStopLossForPosition(openPosition.getId());

        verify(broker, never()).placeOrder(any());
    }

    @Test
    void warmUpTranslatesPortfolioMarginBrokerExceptionToDomainError() {
        AlgotradingRuntimeConfig leveragedConfig = Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "algotradingId"), config.algotradingId())
                .set(Select.field(AlgotradingRuntimeConfig.class, "brokerClientId"), config.brokerClientId())
                .set(Select.field(AlgotradingRuntimeConfig.class, "instrumentPairId"), config.instrumentPairId())
                .set(Select.field(AlgotradingRuntimeConfig.class, "symbol"), config.symbol())
                .set(Select.field(AlgotradingRuntimeConfig.class, "timeframeCode"), config.timeframeCode())
                .set(Select.field(AlgotradingRuntimeConfig.class, "directionMode"), config.directionMode())
                .set(Select.field(AlgotradingRuntimeConfig.class, "exitMode"), ExitMode.TRAILING_STOP)
                .set(Select.field(AlgotradingRuntimeConfig.class, "sizingMode"), config.sizingMode())
                .set(Select.field(AlgotradingRuntimeConfig.class, "orderVolume"), config.orderVolume())
                .set(Select.field(AlgotradingRuntimeConfig.class, "leverage"), 5)
                .set(Select.field(AlgotradingRuntimeConfig.class, "indicators"), config.indicators())
                .set(Select.field(AlgotradingRuntimeConfig.class, "orchestrator"), null)
                .create();
        worker.initialize(leveragedConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort, broker,
                runtimeConfigPort, persistence, positionSizer, signalEvaluator, indicatorRegistry);
        doThrow(new BrokerExecutionException(
                BrokerErrorReason.PORTFOLIO_MARGIN_LEVERAGE_UNSUPPORTED, "SET_LEVERAGE failed: pm mode"))
                .when(broker).setLeverage(leveragedConfig.brokerClientId(), leveragedConfig.instrumentPairId(),
                        leveragedConfig.symbol(), 5);

        worker.warmUp();

        assertThat(worker.isStopped()).isTrue();
        verify(runtimeConfigPort).reportWorkerStatus(
                leveragedConfig.algotradingId(),
                AlgotradingStatus.ERROR,
                TradingEngineBusinessError.PORTFOLIO_MARGIN_LEVERAGE_UNSUPPORTED.messageTemplate().formatted(5));
    }

    private static Stream<Arguments> closeSignalDirections() {
        return Stream.of(
                Arguments.of(SignalType.BUY_CLOSE, PositionSide.LONG, OrderSide.SELL),
                Arguments.of(SignalType.SELL_CLOSE, PositionSide.SHORT, OrderSide.BUY)
        );
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant current) {
            this.current = current;
        }

        private void advance(Duration duration) {
            current = current.plus(duration);
        }

        @Override
        public java.time.ZoneId getZone() {
            return java.time.ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    @Test
    void orchestratorJumpsDirectlyFromLowestToHighestMatchingTimeframeAndReportsToPortal() {
        OrchestratorConditionEvaluator orchestratorEvaluator = org.mockito.Mockito.mock(OrchestratorConditionEvaluator.class);
        AlgotradingRuntimeConfig orchestratedConfig = orchestratedConfig(
                TimeframeCode.M1, List.of(TimeframeCode.M15, TimeframeCode.M5, TimeframeCode.M1));
        AlgotradingWorker orchestratedWorker = new AlgotradingWorker();
        orchestratedWorker.initialize(orchestratedConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort,
                broker, runtimeConfigPort, persistence, positionSizer, signalEvaluator,
                indicatorRegistry, orchestratorEvaluator);

        when(marketHistoryPort.loadRecentCandles(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candle(Instant.parse("2025-01-01T09:50:00Z"), ENTRY_PRICE, ENTRY_PRICE, ENTRY_PRICE, ENTRY_PRICE)));
        when(persistence.loadLatestExecutedSignalDirection(anyLong(), any())).thenReturn(Optional.empty());
        when(persistence.loadOpenPosition(orchestratedConfig.brokerClientId(), orchestratedConfig.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(persistence.hasActiveOrders(orchestratedConfig.brokerClientId(), orchestratedConfig.instrumentPairId()))
                .thenReturn(false);
        when(orchestratorEvaluator.matches(any(BarSeries.class), any()))
                .thenReturn(true, false, false);
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(orchestratedConfig), any()))
                .thenReturn(evaluation(List.of(), new java.util.BitSet()));

        orchestratedWorker.warmUp();
        assertThat(orchestratedWorker.getActiveTimeframe()).isEqualTo(TimeframeCode.M1);

        orchestratedWorker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        assertThat(orchestratedWorker.getActiveTimeframe()).isEqualTo(TimeframeCode.M15);
        verify(runtimeConfigPort).reportWorkerTimeframe(orchestratedConfig.algotradingId(), TimeframeCode.M15);
    }

    @Test
    void orchestratorStaysOnLastActiveTimeframeWhenAllFalseThenStepsDownWhenLowerMatches() {
        OrchestratorConditionEvaluator orchestratorEvaluator = org.mockito.Mockito.mock(OrchestratorConditionEvaluator.class);
        AlgotradingRuntimeConfig orchestratedConfig = orchestratedConfig(
                TimeframeCode.M15, List.of(TimeframeCode.M15, TimeframeCode.M5, TimeframeCode.M1));
        AlgotradingWorker orchestratedWorker = new AlgotradingWorker();
        orchestratedWorker.initialize(orchestratedConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort,
                broker, runtimeConfigPort, persistence, positionSizer, signalEvaluator,
                indicatorRegistry, orchestratorEvaluator);

        when(marketHistoryPort.loadRecentCandles(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candle(Instant.parse("2025-01-01T09:50:00Z"), ENTRY_PRICE, ENTRY_PRICE, ENTRY_PRICE, ENTRY_PRICE)));
        when(persistence.loadLatestExecutedSignalDirection(anyLong(), any())).thenReturn(Optional.empty());
        when(persistence.loadOpenPosition(orchestratedConfig.brokerClientId(), orchestratedConfig.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(persistence.hasActiveOrders(orchestratedConfig.brokerClientId(), orchestratedConfig.instrumentPairId()))
                .thenReturn(false);
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(orchestratedConfig), any()))
                .thenReturn(evaluation(List.of(), new java.util.BitSet()));

        orchestratedWorker.warmUp();

        when(orchestratorEvaluator.matches(any(BarSeries.class), any()))
                .thenReturn(false, false, false);
        orchestratedWorker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));
        assertThat(orchestratedWorker.getActiveTimeframe()).isEqualTo(TimeframeCode.M15);

        when(orchestratorEvaluator.matches(any(BarSeries.class), any()))
                .thenReturn(false, true, false);
        orchestratedWorker.onTick(tick(Instant.parse("2025-01-01T10:02:00Z"), ENTRY_PRICE));
        assertThat(orchestratedWorker.getActiveTimeframe()).isEqualTo(TimeframeCode.M5);
        verify(runtimeConfigPort).reportWorkerTimeframe(orchestratedConfig.algotradingId(), TimeframeCode.M5);
    }

    @Test
    void orchestratorBlocksSwitchWhilePositionOrOrderOpenThenSwitchesOnceFlat() {
        OrchestratorConditionEvaluator orchestratorEvaluator = org.mockito.Mockito.mock(OrchestratorConditionEvaluator.class);
        AlgotradingRuntimeConfig orchestratedConfig = orchestratedConfig(
                TimeframeCode.M1, List.of(TimeframeCode.M15, TimeframeCode.M1));
        AlgotradingWorker orchestratedWorker = new AlgotradingWorker();
        orchestratedWorker.initialize(orchestratedConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort,
                broker, runtimeConfigPort, persistence, positionSizer, signalEvaluator,
                indicatorRegistry, orchestratorEvaluator);

        when(marketHistoryPort.loadRecentCandles(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candle(Instant.parse("2025-01-01T09:50:00Z"), ENTRY_PRICE, ENTRY_PRICE, ENTRY_PRICE, ENTRY_PRICE)));
        when(persistence.loadLatestExecutedSignalDirection(anyLong(), any())).thenReturn(Optional.empty());
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(orchestratedConfig), any()))
                .thenReturn(evaluation(List.of(), new java.util.BitSet()));
        orchestratedWorker.warmUp();

        when(persistence.loadOpenPosition(orchestratedConfig.brokerClientId(), orchestratedConfig.instrumentPairId()))
                .thenReturn(Optional.of(position(PositionSide.LONG, new BigDecimal("95"))));
        orchestratedWorker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));
        assertThat(orchestratedWorker.getActiveTimeframe()).isEqualTo(TimeframeCode.M1);
        verify(persistence, never()).hasActiveOrders(anyLong(), anyLong());
        verify(orchestratorEvaluator, never()).matches(any(), any());

        when(persistence.loadOpenPosition(orchestratedConfig.brokerClientId(), orchestratedConfig.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(persistence.hasActiveOrders(orchestratedConfig.brokerClientId(), orchestratedConfig.instrumentPairId()))
                .thenReturn(true);
        orchestratedWorker.onTick(tick(Instant.parse("2025-01-01T10:02:00Z"), ENTRY_PRICE));
        assertThat(orchestratedWorker.getActiveTimeframe()).isEqualTo(TimeframeCode.M1);
        verify(orchestratorEvaluator, never()).matches(any(), any());

        when(persistence.hasActiveOrders(orchestratedConfig.brokerClientId(), orchestratedConfig.instrumentPairId()))
                .thenReturn(false);
        when(orchestratorEvaluator.matches(any(BarSeries.class), any()))
                .thenReturn(true, false);
        orchestratedWorker.onTick(tick(Instant.parse("2025-01-01T10:03:00Z"), ENTRY_PRICE));
        assertThat(orchestratedWorker.getActiveTimeframe()).isEqualTo(TimeframeCode.M15);
    }

    @Test
    void orchestratorTracksIndependentSignalDirectionPerTimeframeAndSavesSignalTimeframeCode() {
        OrchestratorConditionEvaluator orchestratorEvaluator = org.mockito.Mockito.mock(OrchestratorConditionEvaluator.class);
        AlgotradingRuntimeConfig orchestratedConfig = orchestratedConfig(
                TimeframeCode.M1, List.of(TimeframeCode.M5, TimeframeCode.M1));
        AlgotradingWorker orchestratedWorker = new AlgotradingWorker();
        orchestratedWorker.initialize(orchestratedConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort,
                broker, runtimeConfigPort, persistence, positionSizer, signalEvaluator,
                indicatorRegistry, orchestratorEvaluator);

        when(marketHistoryPort.loadRecentCandles(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candle(Instant.parse("2025-01-01T09:50:00Z"), ENTRY_PRICE, ENTRY_PRICE, ENTRY_PRICE, ENTRY_PRICE)));
        when(persistence.loadLatestExecutedSignalDirection(orchestratedConfig.algotradingId(), TimeframeCode.M1))
                .thenReturn(Optional.of(OrderSide.BUY));
        when(persistence.loadLatestExecutedSignalDirection(orchestratedConfig.algotradingId(), TimeframeCode.M5))
                .thenReturn(Optional.empty());
        when(persistence.loadOpenPosition(orchestratedConfig.brokerClientId(), orchestratedConfig.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(persistence.hasActiveOrders(orchestratedConfig.brokerClientId(), orchestratedConfig.instrumentPairId()))
                .thenReturn(false);
        when(orchestratorEvaluator.matches(any(BarSeries.class), any()))
                .thenReturn(true, false);
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(orchestratedConfig), any()))
                .thenReturn(evaluation(List.of(SignalType.BUY_OPEN), new java.util.BitSet()));
        when(persistence.saveDetectedSignal(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(positionSizer.calculateQuantity(any(), any(), any(), any())).thenReturn(QUANTITY);
        when(broker.placeOrder(any())).thenReturn(receipt("ord-1", QUANTITY, ENTRY_PRICE, BigDecimal.ZERO));
        when(persistence.savePosition(any())).thenAnswer(invocation -> {
            PositionEntity saved = invocation.getArgument(0);
            saved.setId(99L);
            return saved;
        });
        when(persistence.loadPositionById(99L)).thenReturn(Optional.of(position(PositionSide.LONG, null)));
        when(indicatorRegistry.getTrailingStopIndicator(IndicatorCode.SAR.name())).thenReturn(Optional.of(trailingStop));
        when(trailingStop.calculateStopLoss(any(), any(), any())).thenReturn(Optional.of(new BigDecimal("95")));

        orchestratedWorker.warmUp();
        orchestratedWorker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        ArgumentCaptor<SignalEvaluationContext> contextCaptor = ArgumentCaptor.forClass(SignalEvaluationContext.class);
        verify(signalEvaluator).evaluate(any(BarSeries.class), eq(orchestratedConfig), contextCaptor.capture());
        assertThat(contextCaptor.getValue().lastSignalDirection()).isEmpty();

        ArgumentCaptor<SignalEntity> signalCaptor = ArgumentCaptor.forClass(SignalEntity.class);
        verify(persistence).saveDetectedSignal(signalCaptor.capture());
        assertThat(signalCaptor.getValue().getTimeframeCode()).isEqualTo(TimeframeCode.M5);
    }

    private static SignalEvaluationResult evaluation(List<SignalType> actions, java.util.BitSet mask) {
        return Instancio.of(SignalEvaluationResult.class)
                .set(Select.field(SignalEvaluationResult.class, "actions"), actions)
                .set(Select.field(SignalEvaluationResult.class, "resolvedDirectionMask"), mask)
                .set(Select.field(SignalEvaluationResult.class, "indicatorSnapshot"), Map.of())
                .create();
    }

    @Test
    void orchestratorPauseBlocksNewEntriesWhileFlat() {
        OrchestratorConditionEvaluator orchestratorEvaluator = org.mockito.Mockito.mock(OrchestratorConditionEvaluator.class);
        AlgotradingRuntimeConfig pausedConfig = orchestratedConfig(
                TimeframeCode.M1, List.of(TimeframeCode.M1), OrchestratorActionType.PAUSE);
        AlgotradingWorker pausedWorker = new AlgotradingWorker();
        pausedWorker.initialize(pausedConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort,
                broker, runtimeConfigPort, persistence, positionSizer, signalEvaluator,
                indicatorRegistry, orchestratorEvaluator);

        when(marketHistoryPort.loadRecentCandles(anyLong(), any(), anyInt()))
                .thenReturn(List.of(candle(Instant.parse("2025-01-01T09:50:00Z"), ENTRY_PRICE, ENTRY_PRICE, ENTRY_PRICE, ENTRY_PRICE)));
        when(persistence.loadLatestExecutedSignalDirection(anyLong(), any())).thenReturn(Optional.empty());
        when(persistence.loadOpenPosition(pausedConfig.brokerClientId(), pausedConfig.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(persistence.hasActiveOrders(pausedConfig.brokerClientId(), pausedConfig.instrumentPairId()))
                .thenReturn(false);
        when(orchestratorEvaluator.matches(any(BarSeries.class), any())).thenReturn(true);
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(pausedConfig), any()))
                .thenReturn(evaluation(List.of(SignalType.BUY_OPEN), new java.util.BitSet()));
        pausedWorker.warmUp();

        pausedWorker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));

        verify(persistence, never()).saveDetectedSignal(any());
    }

    @Test
    void pauseBlocksNewEntriesButKeepsTrailingStopOfOpenPosition() {
        stubTrailingIndicator();
        OrchestratorConditionEvaluator orchestratorEvaluator = org.mockito.Mockito.mock(OrchestratorConditionEvaluator.class);
        AlgotradingRuntimeConfig pausedConfig = withOrchestrator(TimeframeCode.M1, ExitMode.HYBRID,
                new OrchestratorRuntimeConfig(true, OrchestratorMode.PRIORITY_STICKY, null, List.of(TimeframeCode.M1),
                        List.of(macdCondition(OrchestratorActionType.PAUSE))));
        AlgotradingWorker pausedWorker = new AlgotradingWorker();
        pausedWorker.initialize(pausedConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort,
                broker, runtimeConfigPort, persistence, positionSizer, signalEvaluator,
                indicatorRegistry, orchestratorEvaluator);
        PositionEntity longPosition = position(PositionSide.LONG, new BigDecimal("95.0"));
        OrderEntity stopOrder = Instancio.create(OrderEntity.class);
        when(persistence.loadOpenPosition(pausedConfig.brokerClientId(), pausedConfig.instrumentPairId()))
                .thenReturn(Optional.of(longPosition));
        when(persistence.loadStopOrder(longPosition.getId())).thenReturn(Optional.of(stopOrder));
        when(orchestratorEvaluator.matches(any(BarSeries.class), any())).thenReturn(true);
        when(signalEvaluator.evaluate(any(BarSeries.class), eq(pausedConfig), any()))
                .thenReturn(evaluation(List.of(SignalType.SELL_OPEN), new java.util.BitSet()));
        when(trailingStop.calculateStopLoss(any(BarSeries.class), eq(PositionSide.LONG), any()))
                .thenReturn(Optional.of(new BigDecimal("95.26")));

        pausedWorker.onTick(tick(Instant.parse("2025-01-01T10:01:00Z"), ENTRY_PRICE));
        pausedWorker.onCandleClosed(candle(Instant.parse("2025-01-01T10:00:00Z"),
                new BigDecimal("100"), new BigDecimal("101"), new BigDecimal("94"), new BigDecimal("100")));

        verify(persistence, never()).saveDetectedSignal(any());
        verify(broker).amendStopLoss(any(AmendStopLossCommand.class));
    }

    @Test
    void stepLadderDoesNotSwitchTimeframeWhileLongPositionIsOpen() {
        OrchestratorConditionEvaluator orchestratorEvaluator = org.mockito.Mockito.mock(OrchestratorConditionEvaluator.class);
        AlgotradingRuntimeConfig steppingConfig = steppingConfig(TimeframeCode.M1,
                List.of(TimeframeCode.M1, TimeframeCode.M5), TimeframeCode.M5, ExitMode.HYBRID);
        AlgotradingWorker steppingWorker = new AlgotradingWorker();
        steppingWorker.initialize(steppingConfig, new BarSeriesBuffer(), configValidator, marketHistoryPort,
                broker, runtimeConfigPort, persistence, positionSizer, signalEvaluator,
                indicatorRegistry, orchestratorEvaluator);
        when(persistence.loadOpenPosition(steppingConfig.brokerClientId(), steppingConfig.instrumentPairId()))
                .thenReturn(Optional.of(position(PositionSide.LONG, new BigDecimal("95.0"))));

        steppingWorker.onCandleClosed(candleOf(TimeframeCode.M5, Instant.parse("2025-01-01T10:00:00Z"), ENTRY_PRICE));

        verify(orchestratorEvaluator, never()).matches(any(), any());
        verify(runtimeConfigPort, never()).reportWorkerTimeframe(anyLong(), any());
        assertThat(steppingWorker.getActiveTimeframe()).isEqualTo(TimeframeCode.M1);

        when(persistence.loadOpenPosition(steppingConfig.brokerClientId(), steppingConfig.instrumentPairId()))
                .thenReturn(Optional.empty());
        when(persistence.hasActiveOrders(steppingConfig.brokerClientId(), steppingConfig.instrumentPairId()))
                .thenReturn(false);
        when(orchestratorEvaluator.matches(any(BarSeries.class), eq(List.of(macdCondition(OrchestratorActionType.STEP_UP)))))
                .thenReturn(true);

        steppingWorker.onCandleClosed(candleOf(TimeframeCode.M5, Instant.parse("2025-01-01T10:05:00Z"), ENTRY_PRICE));

        assertThat(steppingWorker.getActiveTimeframe()).isEqualTo(TimeframeCode.M5);
        verify(runtimeConfigPort).reportWorkerTimeframe(steppingConfig.algotradingId(), TimeframeCode.M5);
    }

    private static CandleEvent candleOf(TimeframeCode timeframeCode, Instant openTime, BigDecimal price) {
        return Instancio.of(CandleEvent.class)
                .set(Select.field(CandleEvent.class, "instrumentPairId"), 19L)
                .set(Select.field(CandleEvent.class, "symbol"), SYMBOL)
                .set(Select.field(CandleEvent.class, "timeframeCode"), timeframeCode)
                .set(Select.field(CandleEvent.class, "openTime"), openTime)
                .set(Select.field(CandleEvent.class, "closeTime"), openTime.plus(timeframeCode.duration()))
                .set(Select.field(CandleEvent.class, "open"), price)
                .set(Select.field(CandleEvent.class, "high"), price)
                .set(Select.field(CandleEvent.class, "low"), price)
                .set(Select.field(CandleEvent.class, "close"), price)
                .create();
    }

    private static AlgotradingRuntimeConfig config(ExitMode exitMode) {
        StrategyIndicatorConfig stopIndicator = Instancio.of(StrategyIndicatorConfig.class)
                .set(Select.field(StrategyIndicatorConfig.class, "indicatorCode"), IndicatorCode.SAR)
                .set(Select.field(StrategyIndicatorConfig.class, "alias"), ALIAS_STOP)
                .set(Select.field(StrategyIndicatorConfig.class, "role"), IndicatorRole.TRAILING_STOP)
                .set(Select.field(StrategyIndicatorConfig.class, "conditionGroup"), 1)
                .set(Select.field(StrategyIndicatorConfig.class, "params"), Map.of())
                .create();
        return Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "algotradingId"), 7L)
                .set(Select.field(AlgotradingRuntimeConfig.class, "brokerClientId"), 11L)
                .set(Select.field(AlgotradingRuntimeConfig.class, "instrumentPairId"), 19L)
                .set(Select.field(AlgotradingRuntimeConfig.class, "symbol"), SYMBOL)
                .set(Select.field(AlgotradingRuntimeConfig.class, "timeframeCode"), TimeframeCode.M1)
                .set(Select.field(AlgotradingRuntimeConfig.class, "directionMode"), DirectionMode.BOTH)
                .set(Select.field(AlgotradingRuntimeConfig.class, "exitMode"), exitMode)
                .set(Select.field(AlgotradingRuntimeConfig.class, "sizingMode"), SizingMode.FIXED_VOLUME)
                .set(Select.field(AlgotradingRuntimeConfig.class, "orderVolume"), QUANTITY)
                .set(Select.field(AlgotradingRuntimeConfig.class, "tickSize"), new BigDecimal("0.1"))
                .set(Select.field(AlgotradingRuntimeConfig.class, "stepSize"), new BigDecimal("0.1"))
                .set(Select.field(AlgotradingRuntimeConfig.class, "leverage"), 1)
                .set(Select.field(AlgotradingRuntimeConfig.class, "indicators"), List.of(stopIndicator))
                .set(Select.field(AlgotradingRuntimeConfig.class, "orchestrator"), null)
                .create();
    }

    private static AlgotradingRuntimeConfig orchestratedConfig(TimeframeCode initialTf, List<TimeframeCode> ladder) {
        return orchestratedConfig(initialTf, ladder, OrchestratorActionType.ACTIVATE);
    }

    private static AlgotradingRuntimeConfig orchestratedConfig(TimeframeCode initialTf, List<TimeframeCode> ladder,
                                                               OrchestratorActionType actionType) {
        return withOrchestrator(initialTf, ExitMode.TRAILING_STOP, new OrchestratorRuntimeConfig(
                true, OrchestratorMode.PRIORITY_STICKY, null, ladder, List.of(macdCondition(actionType))));
    }

    private static AlgotradingRuntimeConfig steppingConfig(TimeframeCode initialTf, List<TimeframeCode> ladder,
                                                           TimeframeCode observer, ExitMode exitMode) {
        return withOrchestrator(initialTf, exitMode, new OrchestratorRuntimeConfig(
                true, OrchestratorMode.STEP_LADDER, observer, ladder,
                List.of(macdCondition(OrchestratorActionType.STEP_UP))));
    }

    private static AlgotradingRuntimeConfig withOrchestrator(TimeframeCode initialTf, ExitMode exitMode,
                                                             OrchestratorRuntimeConfig orchestrator) {
        AlgotradingRuntimeConfig base = config(exitMode);
        return new AlgotradingRuntimeConfig(
                base.algotradingId(), base.brokerClientId(), base.instrumentPairId(),
                base.symbol(), initialTf, base.directionMode(),
                base.exitMode(), base.sizingMode(), base.orderVolume(),
                base.tickSize(), base.stepSize(), base.minOrderQty(),
                base.maxOrderQty(), base.minNotionalValue(), base.leverage(),
                base.indicators(), orchestrator
        );
    }

    private static OrchestratorConditionConfig macdCondition(OrchestratorActionType actionType) {
        return new OrchestratorConditionConfig(
                IndicatorCode.MACD, Map.of(), "macd",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD,
               BigDecimal.ZERO, null, Map.of(), null, 1, actionType
        );
    }

    private static PositionEntity position(PositionSide side, BigDecimal stop) {
        PositionEntity position = Instancio.create(PositionEntity.class);
        position.setId(23L);
        position.setBrokerClientId(11L);
        position.setInstrumentPairId(19L);
        position.setSide(side);
        position.setStatus(PositionStatus.OPEN);
        position.setQuantity(QUANTITY);
        position.setAvgEntryPrice(ENTRY_PRICE);
        position.setCurrentStopLoss(stop);
        position.setRealizedPnl(BigDecimal.ZERO);
        position.setTotalCommission(BigDecimal.ZERO);
        position.setCurrency(SYMBOL);
        return position;
    }

    private static OrderExecutionReceipt receipt(String exchangeOrderId, BigDecimal filledQuantity,
                                                 BigDecimal avgFillPrice, BigDecimal commission) {
        return Instancio.of(OrderExecutionReceipt.class)
                .set(Select.field(OrderExecutionReceipt.class, "exchangeOrderId"), exchangeOrderId)
                .set(Select.field(OrderExecutionReceipt.class, "status"), OrderStatus.FILLED)
                .set(Select.field(OrderExecutionReceipt.class, "filledQuantity"), filledQuantity)
                .set(Select.field(OrderExecutionReceipt.class, "avgFillPrice"), avgFillPrice)
                .set(Select.field(OrderExecutionReceipt.class, "commission"), commission)
                .create();
    }

    private static OrderExecutionReceipt receiptWithStatus(String exchangeOrderId, OrderStatus status,
                                                           BigDecimal filledQuantity, BigDecimal avgFillPrice,
                                                           BigDecimal commission, String rejectReason) {
        return receiptWithStatus(exchangeOrderId, status, filledQuantity, avgFillPrice,
                commission, rejectReason, false);
    }

    private static OrderExecutionReceipt receiptWithStatus(String exchangeOrderId, OrderStatus status,
                                                           BigDecimal filledQuantity, BigDecimal avgFillPrice,
                                                           BigDecimal commission, String rejectReason,
                                                           boolean insufficientFunds) {
        return Instancio.of(OrderExecutionReceipt.class)
                .set(Select.field(OrderExecutionReceipt.class, "exchangeOrderId"), exchangeOrderId)
                .set(Select.field(OrderExecutionReceipt.class, "status"), status)
                .set(Select.field(OrderExecutionReceipt.class, "filledQuantity"), filledQuantity)
                .set(Select.field(OrderExecutionReceipt.class, "avgFillPrice"), avgFillPrice)
                .set(Select.field(OrderExecutionReceipt.class, "commission"), commission)
                .set(Select.field(OrderExecutionReceipt.class, "rejectReason"), rejectReason)
                .set(Select.field(OrderExecutionReceipt.class, "insufficientFunds"), insufficientFunds)
                .create();
    }

    private static TickEvent tick(Instant timestamp, BigDecimal price) {
        return Instancio.of(TickEvent.class)
                .set(Select.field(TickEvent.class, "instrumentPairId"), 19L)
                .set(Select.field(TickEvent.class, "symbol"), SYMBOL)
                .set(Select.field(TickEvent.class, "lastPrice"), price)
                .set(Select.field(TickEvent.class, "timestamp"), timestamp)
                .create();
    }

    private static CandleEvent candle(Instant openTime, BigDecimal open, BigDecimal high,
                                      BigDecimal low, BigDecimal close) {
        return Instancio.of(CandleEvent.class)
                .set(Select.field(CandleEvent.class, "instrumentPairId"), 19L)
                .set(Select.field(CandleEvent.class, "symbol"), SYMBOL)
                .set(Select.field(CandleEvent.class, "timeframeCode"), TimeframeCode.M1)
                .set(Select.field(CandleEvent.class, "openTime"), openTime)
                .set(Select.field(CandleEvent.class, "closeTime"), openTime.plusSeconds(60))
                .set(Select.field(CandleEvent.class, "open"), open)
                .set(Select.field(CandleEvent.class, "high"), high)
                .set(Select.field(CandleEvent.class, "low"), low)
                .set(Select.field(CandleEvent.class, "close"), close)
                .set(Select.field(CandleEvent.class, "volume"), BigDecimal.ONE)
                .set(Select.field(CandleEvent.class, "closed"), true)
                .create();
    }
}
