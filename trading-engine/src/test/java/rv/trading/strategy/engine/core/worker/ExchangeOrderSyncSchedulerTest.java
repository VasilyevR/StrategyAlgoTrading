package rv.trading.strategy.engine.core.worker;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.contracts.enums.TimeInForce;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import rv.trading.strategy.engine.persistence.entity.OrderEntity;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExchangeOrderSyncSchedulerTest {

    private static final long ALGOTRADING_ID = 7L;
    private static final long BROKER_CLIENT_ID = 11L;
    private static final long INSTRUMENT_PAIR_ID = 19L;
    private static final String SYMBOL = "BTCUSDT";

    @Mock
    private WorkerPersistenceService persistenceService;

    @Mock
    private BrokerExecutionPort brokerExecutionPort;

    @Mock
    private RuntimeConfigPort runtimeConfigPort;

    @Mock
    private AlgotradingWorkerManager workerManager;

    private ExchangeOrderSyncScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new ExchangeOrderSyncScheduler(
                persistenceService, brokerExecutionPort, runtimeConfigPort, workerManager);
        lenient().doAnswer(invocation -> {
            PositionEntity position = invocation.getArgument(0, PositionEntity.class);
            if (position.getId() == null) {
                position.setId(41L);
            }
            return position;
        }).when(persistenceService).savePosition(any(PositionEntity.class));
        lenient().doAnswer(invocation -> invocation.getArgument(0, OrderEntity.class))
                .when(persistenceService).saveOrder(any(OrderEntity.class));
        when(runtimeConfigPort.loadActiveConfigs()).thenReturn(List.of(runtimeConfig()));
    }

    @Test
    void filledDeferredOpeningOrderCreatesAndLinksPositionAndRequestsProtectiveStop() {
        OrderEntity order = order(OrderType.MARKET, OrderStatus.OPEN, null);
        doAnswer(invocation -> {
            OrderEntity saved = invocation.getArgument(0, OrderEntity.class);
            saved.setPositionId(41L);
            return saved;
        }).when(persistenceService).completeDeferredOpen(order, SYMBOL);
        when(persistenceService.loadActiveOrders()).thenReturn(List.of(order));
        when(brokerExecutionPort.fetchOrderReceipt(BROKER_CLIENT_ID, INSTRUMENT_PAIR_ID, SYMBOL,
                order.getExternalOrderId())).thenReturn(Optional.of(receipt(
                OrderStatus.FILLED, new BigDecimal("2.5"), new BigDecimal("100"), new BigDecimal("0.2"))));

        scheduler.syncActiveOrders();

        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(order.getFilledQuantity()).isEqualByComparingTo("2.5");
        assertThat(order.getAvgFillPrice()).isEqualByComparingTo("100");
        assertThat(order.getPositionId()).isEqualTo(41L);
        verify(persistenceService).completeDeferredOpen(order, SYMBOL);
        verify(persistenceService, never()).saveOrder(order);
        verify(workerManager).ensureStopLossForOpenPosition(ALGOTRADING_ID, 41L);
    }

    @ParameterizedTest
    @EnumSource(value = ExitMode.class, names = {"HYBRID", "TRAILING_STOP"})
    void openPositionWithoutActiveStopRequestsProtection(ExitMode exitMode) {
        when(runtimeConfigPort.loadActiveConfigs()).thenReturn(List.of(runtimeConfig(exitMode)));
        PositionEntity position = position();
        when(persistenceService.loadOpenPositions(ALGOTRADING_ID)).thenReturn(List.of(position));

        scheduler.syncActiveOrders();

        verify(workerManager).ensureStopLossForOpenPosition(ALGOTRADING_ID, position.getId());
    }

    @Test
    void signalMarketModeDoesNotRequestProtection() {
        when(runtimeConfigPort.loadActiveConfigs()).thenReturn(List.of(runtimeConfig(ExitMode.SIGNAL_MARKET)));

        scheduler.syncActiveOrders();

        verify(persistenceService, never()).loadOpenPositions(ALGOTRADING_ID);
        verify(workerManager, never()).ensureStopLossForOpenPosition(any(), any());
    }

    @Test
    void openPositionWithActiveStopDoesNotRequestProtection() {
        PositionEntity position = position();
        when(persistenceService.loadOpenPositions(ALGOTRADING_ID)).thenReturn(List.of(position));
        when(persistenceService.loadStopOrder(position.getId())).thenReturn(Optional.of(order(
                OrderType.STOP, OrderStatus.OPEN, position.getId())));

        scheduler.syncActiveOrders();

        verify(workerManager, never()).ensureStopLossForOpenPosition(any(), any());
    }

    @Test
    void filledDeferredClosingOrderClosesLinkedOpenPositionWithRealizedPnl() {
        PositionEntity position = position();
        OrderEntity order = order(OrderType.MARKET, OrderStatus.OPEN, position.getId());
        when(persistenceService.loadActiveOrders()).thenReturn(List.of(order));
        when(persistenceService.loadPositionById(position.getId())).thenReturn(Optional.of(position));
        when(brokerExecutionPort.fetchOrderReceipt(BROKER_CLIENT_ID, INSTRUMENT_PAIR_ID, SYMBOL,
                order.getExternalOrderId())).thenReturn(Optional.of(receipt(
                OrderStatus.FILLED, new BigDecimal("2.5"), new BigDecimal("110"), new BigDecimal("0.3"))));

        scheduler.syncActiveOrders();

        verify(persistenceService).savePosition(position);
        assertThat(position.getStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(position.getRealizedPnl()).isEqualByComparingTo("24.5");
        assertThat(position.getTotalCommission()).isEqualByComparingTo("0.5");
        verify(persistenceService).markSignalExecuted(order.getSignalId());
        verify(workerManager, never()).ensureStopLossForOpenPosition(any(), any());
    }

    @Test
    void filledStopOrderClosesLinkedOpenPositionWithNetRealizedPnl() {
        PositionEntity position = position();
        OrderEntity stopOrder = order(OrderType.STOP, OrderStatus.OPEN, position.getId());
        when(persistenceService.loadActiveOrders()).thenReturn(List.of(stopOrder));
        when(persistenceService.loadPositionById(position.getId())).thenReturn(Optional.of(position));
        when(brokerExecutionPort.fetchOrderReceipt(BROKER_CLIENT_ID, INSTRUMENT_PAIR_ID, SYMBOL,
                stopOrder.getExternalOrderId())).thenReturn(Optional.of(receipt(
                OrderStatus.FILLED, new BigDecimal("2.5"), new BigDecimal("95"), new BigDecimal("0.4"))));

        scheduler.syncActiveOrders();

        verify(persistenceService).savePosition(position);
        assertThat(position.getStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(position.getTotalCommission()).isEqualByComparingTo("0.6");
        assertThat(position.getRealizedPnl()).isEqualByComparingTo("-13.1");
        verify(workerManager, never()).ensureStopLossForOpenPosition(any(), any());
    }

    private static AlgotradingRuntimeConfig runtimeConfig() {
        return runtimeConfig(ExitMode.HYBRID);
    }

    private static AlgotradingRuntimeConfig runtimeConfig(ExitMode exitMode) {
        return Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "algotradingId"), ALGOTRADING_ID)
                .set(Select.field(AlgotradingRuntimeConfig.class, "brokerClientId"), BROKER_CLIENT_ID)
                .set(Select.field(AlgotradingRuntimeConfig.class, "instrumentPairId"), INSTRUMENT_PAIR_ID)
                .set(Select.field(AlgotradingRuntimeConfig.class, "symbol"), SYMBOL)
                .set(Select.field(AlgotradingRuntimeConfig.class, "timeframeCode"), TimeframeCode.M1)
                .set(Select.field(AlgotradingRuntimeConfig.class, "directionMode"), DirectionMode.BOTH)
                .set(Select.field(AlgotradingRuntimeConfig.class, "exitMode"), exitMode)
                .set(Select.field(AlgotradingRuntimeConfig.class, "sizingMode"), SizingMode.FIXED_VOLUME)
                .set(Select.field(AlgotradingRuntimeConfig.class, "orderVolume"), new BigDecimal("2.5"))
                .set(Select.field(AlgotradingRuntimeConfig.class, "indicators"), List.of())
                .create();
    }

    private static OrderEntity order(OrderType orderType, OrderStatus status, Long positionId) {
        return Instancio.of(OrderEntity.class)
                .set(Select.field(OrderEntity.class, "brokerClientId"), BROKER_CLIENT_ID)
                .set(Select.field(OrderEntity.class, "instrumentPairId"), INSTRUMENT_PAIR_ID)
                .set(Select.field(OrderEntity.class, "positionId"), positionId)
                .set(Select.field(OrderEntity.class, "algotradingId"), ALGOTRADING_ID)
                .set(Select.field(OrderEntity.class, "externalOrderId"), "exchange-order")
                .set(Select.field(OrderEntity.class, "clientOrderId"), "client-order-" + orderType)
                .set(Select.field(OrderEntity.class, "side"), OrderSide.BUY)
                .set(Select.field(OrderEntity.class, "orderType"), orderType)
                .set(Select.field(OrderEntity.class, "timeInForce"), TimeInForce.GTC)
                .set(Select.field(OrderEntity.class, "quantity"), new BigDecimal("2.5"))
                .set(Select.field(OrderEntity.class, "filledQuantity"), BigDecimal.ZERO)
                .set(Select.field(OrderEntity.class, "commission"), BigDecimal.ZERO)
                .set(Select.field(OrderEntity.class, "status"), status)
                .create();
    }

    private static PositionEntity position() {
        return Instancio.of(PositionEntity.class)
                .set(Select.field(PositionEntity.class, "id"), 23L)
                .set(Select.field(PositionEntity.class, "brokerClientId"), BROKER_CLIENT_ID)
                .set(Select.field(PositionEntity.class, "instrumentPairId"), INSTRUMENT_PAIR_ID)
                .set(Select.field(PositionEntity.class, "side"), PositionSide.LONG)
                .set(Select.field(PositionEntity.class, "status"), PositionStatus.OPEN)
                .set(Select.field(PositionEntity.class, "quantity"), new BigDecimal("2.5"))
                .set(Select.field(PositionEntity.class, "avgEntryPrice"), new BigDecimal("100"))
                .set(Select.field(PositionEntity.class, "realizedPnl"), BigDecimal.ZERO)
                .set(Select.field(PositionEntity.class, "totalCommission"), new BigDecimal("0.2"))
                .set(Select.field(PositionEntity.class, "currency"), SYMBOL)
                .create();
    }

    private static OrderExecutionReceipt receipt(OrderStatus status, BigDecimal quantity,
                                                 BigDecimal avgPrice, BigDecimal commission) {
        return Instancio.of(OrderExecutionReceipt.class)
                .set(Select.field(OrderExecutionReceipt.class, "exchangeOrderId"), "exchange-order")
                .set(Select.field(OrderExecutionReceipt.class, "status"), status)
                .set(Select.field(OrderExecutionReceipt.class, "filledQuantity"), quantity)
                .set(Select.field(OrderExecutionReceipt.class, "avgFillPrice"), avgPrice)
                .set(Select.field(OrderExecutionReceipt.class, "commission"), commission)
                .set(Select.field(OrderExecutionReceipt.class, "commissionAsset"), "USDT")
                .create();
    }
}
