package rv.trading.strategy.engine.core.worker;

import lombok.extern.slf4j.Slf4j;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.contracts.enums.SignalStatus;
import rv.trading.strategy.contracts.enums.SignalType;
import rv.trading.strategy.contracts.enums.TimeInForce;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import rv.trading.strategy.engine.core.port.execution.PlaceOrderCommand;
import rv.trading.strategy.engine.core.sizing.AccountMarginGuard;
import rv.trading.strategy.engine.core.sizing.OrderSizingException;
import rv.trading.strategy.engine.core.sizing.PositionSizer;
import rv.trading.strategy.engine.persistence.entity.OrderEntity;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;
import rv.trading.strategy.engine.persistence.entity.SignalEntity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Supplier;

@Slf4j
class WorkerOrderExecutor {

    private final AlgotradingRuntimeConfig config;
    private final Supplier<BarSeriesBuffer> activeBufferSupplier;
    private final BrokerExecutionPort brokerExecutionPort;
    private final WorkerPersistenceService persistenceService;
    private final PositionSizer positionSizer;
    private final WorkerStopLossManager stopLossManager;
    private final AccountMarginGuard accountMarginGuard;

    WorkerOrderExecutor(AlgotradingRuntimeConfig config,
                        Supplier<BarSeriesBuffer> activeBufferSupplier,
                        BrokerExecutionPort brokerExecutionPort,
                        WorkerPersistenceService persistenceService,
                        PositionSizer positionSizer,
                        WorkerStopLossManager stopLossManager) {
        this(config, activeBufferSupplier, brokerExecutionPort, persistenceService,
                positionSizer, stopLossManager, new AccountMarginGuard());
    }

    WorkerOrderExecutor(AlgotradingRuntimeConfig config,
                        Supplier<BarSeriesBuffer> activeBufferSupplier,
                        BrokerExecutionPort brokerExecutionPort,
                        WorkerPersistenceService persistenceService,
                        PositionSizer positionSizer,
                        WorkerStopLossManager stopLossManager,
                        AccountMarginGuard accountMarginGuard) {
        this.config = config;
        this.activeBufferSupplier = activeBufferSupplier;
        this.brokerExecutionPort = brokerExecutionPort;
        this.persistenceService = persistenceService;
        this.positionSizer = positionSizer;
        this.stopLossManager = stopLossManager;
        this.accountMarginGuard = accountMarginGuard;
    }

    void executeAction(SignalType action, BigDecimal triggerPrice, SignalEntity signal) {
        executeAction(action, triggerPrice, signal, null);
    }

    void executeAction(SignalType action, BigDecimal triggerPrice, SignalEntity signal, Instant barBeginTime) {
        if (action == SignalType.BUY_CLOSE || action == SignalType.SELL_CLOSE) {
            executeClose(action, triggerPrice, signal);
        } else {
            executeOpen(action, triggerPrice, signal, barBeginTime);
        }
    }

    void executeOpen(SignalType action, BigDecimal triggerPrice, SignalEntity signal) {
        executeOpen(action, triggerPrice, signal, null);
    }

    void executeOpen(SignalType action, BigDecimal triggerPrice, SignalEntity signal, Instant barBeginTime) {
        accountMarginGuard.executeWithAccountLock(config.brokerClientId(),
                () -> executeOpenLocked(action, triggerPrice, signal, barBeginTime));
    }

    private void executeOpenLocked(SignalType action, BigDecimal triggerPrice, SignalEntity signal, Instant barBeginTime) {
        if (persistenceService.loadOpenPosition(config.brokerClientId(), config.instrumentPairId()).isPresent()
                || persistenceService.hasActiveOrders(config.brokerClientId(), config.instrumentPairId())) {
            persistenceService.updateSignalStatus(signal, SignalStatus.IGNORED, null);
            return;
        }

        OrderSide orderSide = action == SignalType.BUY_OPEN ? OrderSide.BUY : OrderSide.SELL;
        TimeframeCode timeframeCode = signal.getTimeframeCode() != null
                ? signal.getTimeframeCode()
                : config.timeframeCode();
        String clientOrderId = DeterministicClientOrderIds.openClientOrderId(
                config.algotradingId(), timeframeCode, barBeginTime, orderSide);
        if (persistenceService.findOrderByClientOrderId(clientOrderId).isPresent()) {
            log.info("Skipping duplicate open order for existing clientOrderId={}, algotradingId={}, signalId={}",
                    clientOrderId, config.algotradingId(), signal.getId());
            persistenceService.updateSignalStatus(signal, SignalStatus.IGNORED, null);
            return;
        }

        PositionSide positionSide = action == SignalType.BUY_OPEN ? PositionSide.LONG : PositionSide.SHORT;
        BigDecimal quantity = positionSizer.calculateQuantity(config, activeBufferSupplier.get().series(), positionSide, triggerPrice);
        PlaceOrderCommand command = new PlaceOrderCommand(
                config.brokerClientId(), config.instrumentPairId(), config.symbol(),
                clientOrderId,
                orderSide, OrderType.MARKET, TimeInForce.GTC, quantity, null, null, false);
        OrderExecutionReceipt receipt = brokerExecutionPort.placeOrder(command);

        log.info("Broker order result: algotradingId={}, side={}, type={}, qty={}, status={}, orderId={}, avgPrice={}, rejectReason={}",
                config.algotradingId(), command.side(), command.orderType(), command.quantity(),
                receipt.status(), receipt.exchangeOrderId(), receipt.avgFillPrice(), receipt.rejectReason());

        OrderEntity marketOrder = buildMarketOrderEntity(null, signal, command, receipt);
        if (receipt.status() == OrderStatus.REJECTED || receipt.status() == OrderStatus.CANCELED) {
            persistenceService.saveOrder(marketOrder);
            if (receipt.insufficientFunds()) {
                throw new OrderSizingException("Insufficient funds: " + receipt.rejectReason(), true);
            }
            throw new IllegalStateException("Order rejected by broker: " + receipt.rejectReason());
        }
        if (receipt.status() != OrderStatus.FILLED) {
            persistenceService.saveOrder(marketOrder);
            markSignalDetected(signal);
            return;
        }

        BigDecimal filledQuantity = receipt.filledQuantity() != null && receipt.filledQuantity().signum() > 0
                ? receipt.filledQuantity()
                : quantity;
        BigDecimal entryPrice = receipt.avgFillPrice() != null && receipt.avgFillPrice().signum() > 0
                ? receipt.avgFillPrice()
                : triggerPrice;
        PositionEntity position = buildOpenPositionEntity(positionSide, filledQuantity, entryPrice, receipt);
        position = persistenceService.savePosition(position);

        marketOrder.setPositionId(position.getId());
        persistenceService.saveOrder(marketOrder);
        if (stopLossManager.usesProtectiveStop()) {
            stopLossManager.ensureStopLossForPosition(position.getId());
        }
        markSignalExecuted(signal);
    }

    void executeClose(SignalType action, BigDecimal triggerPrice, SignalEntity signal) {
        Optional<PositionEntity> openPosition = persistenceService.loadOpenPosition(
                config.brokerClientId(), config.instrumentPairId());
        if (openPosition.isEmpty()) {
            persistenceService.updateSignalStatus(signal, SignalStatus.IGNORED, null);
            return;
        }
        PositionEntity position = openPosition.get();
        boolean sideMatches = (action == SignalType.BUY_CLOSE && position.getSide() == PositionSide.LONG)
                || (action == SignalType.SELL_CLOSE && position.getSide() == PositionSide.SHORT);
        if (!sideMatches) {
            persistenceService.updateSignalStatus(signal, SignalStatus.IGNORED, null);
            return;
        }

        OrderSide orderSide = action == SignalType.BUY_CLOSE ? OrderSide.SELL : OrderSide.BUY;
        String clientOrderId = DeterministicClientOrderIds.closeClientOrderId(
                config.algotradingId(), position.getId(), orderSide);
        Optional<OrderEntity> existingCloseOrder = persistenceService.findOrderByClientOrderId(clientOrderId);
        if (existingCloseOrder.isPresent()) {
            log.info("Skipping duplicate close order for existing clientOrderId={}, algotradingId={}, positionId={}, signalId={}",
                    clientOrderId, config.algotradingId(), position.getId(), signal.getId());
            if (WorkerPersistenceService.ACTIVE_ORDER_STATUSES.contains(existingCloseOrder.get().getStatus())) {
                markSignalDetected(signal);
            } else {
                persistenceService.updateSignalStatus(signal, SignalStatus.IGNORED, null);
            }
            return;
        }

        WorkerStopLossManager.StopReconciliation reconciliation =
                stopLossManager.reconcileOrCancelActiveStop(position, triggerPrice);
        if (reconciliation == WorkerStopLossManager.StopReconciliation.CLOSED_BY_STOP) {
            markSignalExecuted(signal);
            return;
        }
        if (reconciliation == WorkerStopLossManager.StopReconciliation.ALREADY_CLOSED) {
            return;
        }

        PlaceOrderCommand command = new PlaceOrderCommand(
                config.brokerClientId(), config.instrumentPairId(), config.symbol(),
                clientOrderId,
                orderSide, OrderType.MARKET, TimeInForce.GTC, position.getQuantity(), null, null, true);
        OrderExecutionReceipt receipt = brokerExecutionPort.placeOrder(command);

        log.info("Broker order result: algotradingId={}, side={}, type={}, qty={}, status={}, orderId={}, avgPrice={}, rejectReason={}",
                config.algotradingId(), command.side(), command.orderType(), command.quantity(),
                receipt.status(), receipt.exchangeOrderId(), receipt.avgFillPrice(), receipt.rejectReason());

        OrderEntity order = buildMarketOrderEntity(position.getId(), signal, command, receipt);
        persistenceService.saveOrder(order);

        if (receipt.status() == OrderStatus.REJECTED || receipt.status() == OrderStatus.CANCELED) {
            throw new IllegalStateException("Order rejected by broker: " + receipt.rejectReason());
        }
        if (receipt.status() != OrderStatus.FILLED) {
            markSignalDetected(signal);
            return;
        }

        BigDecimal closePrice = receipt.avgFillPrice() != null && receipt.avgFillPrice().signum() > 0
                ? receipt.avgFillPrice()
                : triggerPrice;
        BigDecimal realizedPnl = calculateRealizedPnl(position, closePrice);
        BigDecimal totalCommission = nonNullOrZero(position.getTotalCommission()).add(nonNullOrZero(order.getCommission()));
        position.setStatus(PositionStatus.CLOSED);
        position.setClosedAt(Instant.now());
        position.setTotalCommission(totalCommission);
        position.setRealizedPnl(realizedPnl.subtract(totalCommission));
        persistenceService.savePosition(position);
        markSignalExecuted(signal);
    }

    private OrderEntity buildMarketOrderEntity(Long positionId,
                                               SignalEntity signal,
                                               PlaceOrderCommand command,
                                               OrderExecutionReceipt receipt) {
        OrderEntity order = new OrderEntity();
        order.setBrokerClientId(config.brokerClientId());
        order.setInstrumentPairId(config.instrumentPairId());
        order.setPositionId(positionId);
        order.setAlgotradingId(config.algotradingId());
        order.setSignalId(signal.getId());
        order.setExternalOrderId(receipt.exchangeOrderId());
        order.setClientOrderId(command.clientOrderId());
        order.setSide(command.side());
        order.setOrderType(OrderType.MARKET);
        order.setTimeInForce(TimeInForce.GTC);
        order.setOutsideRth(false);
        order.setQuantity(command.quantity());
        order.setFilledQuantity(nonNullOrZero(receipt.filledQuantity()));
        order.setAvgFillPrice(receipt.avgFillPrice());
        order.setCommission(nonNullOrZero(receipt.commission()));
        order.setCommissionCurrency(receipt.commissionAsset());
        order.setStatus(receipt.status());
        order.setRejectReason(receipt.rejectReason());
        return order;
    }

    private PositionEntity buildOpenPositionEntity(PositionSide positionSide,
                                                   BigDecimal filledQuantity,
                                                   BigDecimal entryPrice,
                                                   OrderExecutionReceipt receipt) {
        PositionEntity position = new PositionEntity();
        position.setBrokerClientId(config.brokerClientId());
        position.setInstrumentPairId(config.instrumentPairId());
        position.setAlgotradingId(config.algotradingId());
        position.setSide(positionSide);
        position.setStatus(PositionStatus.OPEN);
        position.setQuantity(filledQuantity);
        position.setAvgEntryPrice(entryPrice);
        position.setRealizedPnl(BigDecimal.ZERO);
        position.setTotalCommission(nonNullOrZero(receipt.commission()));
        position.setCurrency(config.symbol());
        return position;
    }

    private static BigDecimal calculateRealizedPnl(PositionEntity position, BigDecimal closePrice) {
        BigDecimal entry = position.getAvgEntryPrice();
        return position.getSide() == PositionSide.LONG
                ? closePrice.subtract(entry).multiply(position.getQuantity())
                : entry.subtract(closePrice).multiply(position.getQuantity());
    }

    private void markSignalExecuted(SignalEntity signal) {
        if (signal.getStatus() != SignalStatus.EXECUTED
                && signal.getStatus() != SignalStatus.FAILED
                && signal.getStatus() != SignalStatus.IGNORED) {
            persistenceService.updateSignalStatus(signal, SignalStatus.EXECUTED, null);
        }
    }

    private void markSignalDetected(SignalEntity signal) {
        if (signal.getStatus() != SignalStatus.FAILED && signal.getStatus() != SignalStatus.IGNORED
                && signal.getStatus() != SignalStatus.DETECTED) {
            persistenceService.updateSignalStatus(signal, SignalStatus.DETECTED, null);
        }
    }

    private static BigDecimal nonNullOrZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
