package rv.trading.strategy.engine.core.worker;

import lombok.extern.slf4j.Slf4j;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.contracts.enums.TimeInForce;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;
import rv.trading.strategy.engine.core.indicator.TrailingStopIndicator;
import rv.trading.strategy.engine.core.port.execution.AmendStopLossCommand;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import rv.trading.strategy.engine.core.port.execution.PlaceOrderCommand;
import rv.trading.strategy.engine.core.sizing.OrderSizingException;
import rv.trading.strategy.engine.core.sizing.PositionSizer;
import rv.trading.strategy.engine.persistence.entity.OrderEntity;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Supplier;

@Slf4j
class WorkerStopLossManager {

    enum StopReconciliation {
        PROCEED_TO_MARKET_CLOSE,
        CLOSED_BY_STOP,
        ALREADY_CLOSED
    }

    private final AlgotradingRuntimeConfig config;
    private final Supplier<BarSeriesBuffer> activeBufferSupplier;
    private final BrokerExecutionPort brokerExecutionPort;
    private final WorkerPersistenceService persistenceService;
    private final IndicatorRegistry indicatorRegistry;

    WorkerStopLossManager(AlgotradingRuntimeConfig config,
                          Supplier<BarSeriesBuffer> activeBufferSupplier,
                          BrokerExecutionPort brokerExecutionPort,
                          WorkerPersistenceService persistenceService,
                          IndicatorRegistry indicatorRegistry) {
        this.config = config;
        this.activeBufferSupplier = activeBufferSupplier;
        this.brokerExecutionPort = brokerExecutionPort;
        this.persistenceService = persistenceService;
        this.indicatorRegistry = indicatorRegistry;
    }

    boolean usesProtectiveStop() {
        return config.exitMode() == ExitMode.TRAILING_STOP || config.exitMode() == ExitMode.HYBRID;
    }

    void ensureStopLossForPosition(Long positionId) {
        if (positionId == null || !usesProtectiveStop()) {
            return;
        }
        Optional<PositionEntity> positionOpt = persistenceService.loadPositionById(positionId);
        if (positionOpt.isEmpty()) {
            return;
        }
        PositionEntity position = positionOpt.get();
        if (position.getStatus() != PositionStatus.OPEN || position.getQuantity() == null
                || position.getQuantity().signum() <= 0 || position.getAvgEntryPrice() == null
                || persistenceService.loadStopOrder(positionId).isPresent()) {
            return;
        }
        String clientOrderId = DeterministicClientOrderIds.stopClientOrderId(
                config.algotradingId(), position.getId());
        if (persistenceService.findOrderByClientOrderId(clientOrderId).isPresent()) {
            log.warn("Cannot place missing protective stop: clientOrderId={} already exists, algotradingId={}, positionId={}",
                    clientOrderId, config.algotradingId(), position.getId());
            return;
        }

        BigDecimal roundedStop = roundStop(calculateTrailingStop(position.getSide()), position.getSide());
        BigDecimal entryPrice = position.getAvgEntryPrice();
        if ((position.getSide() == PositionSide.LONG && roundedStop.compareTo(entryPrice) >= 0)
                || (position.getSide() == PositionSide.SHORT && roundedStop.compareTo(entryPrice) <= 0)) {
            throw new OrderSizingException(PositionSizer.INVALID_STOP_MESSAGE);
        }

        position.setCurrentStopLoss(roundedStop);
        persistenceService.savePosition(position);
        PlaceOrderCommand command = new PlaceOrderCommand(
                config.brokerClientId(), config.instrumentPairId(), config.symbol(),
                clientOrderId,
                position.getSide() == PositionSide.LONG ? OrderSide.SELL : OrderSide.BUY,
                OrderType.STOP, TimeInForce.GTC, position.getQuantity(), null, roundedStop, true);
        OrderExecutionReceipt receipt = brokerExecutionPort.placeOrder(command);

        OrderEntity stopOrder = createStopOrderEntity(position, command, receipt, roundedStop);
        persistenceService.saveOrder(stopOrder);
    }

    void trailStopLoss(PositionEntity position, BigDecimal candleClose) {
        BigDecimal newStop = calculateTrailingStop(position.getSide());
        BigDecimal roundedStop = roundStop(newStop, position.getSide());
        BigDecimal currentStop = position.getCurrentStopLoss();
        if (position.getSide() == PositionSide.LONG) {
            if (currentStop == null || roundedStop.compareTo(currentStop) <= 0
                    || roundedStop.compareTo(candleClose) >= 0) {
                return;
            }
        } else if (currentStop == null || roundedStop.compareTo(currentStop) >= 0
                || roundedStop.compareTo(candleClose) <= 0) {
            return;
        }

        Optional<OrderEntity> stopOrder = persistenceService.loadStopOrder(position.getId());
        String exchangeOrderId = stopOrder.map(OrderEntity::getExternalOrderId).orElse(null);
        brokerExecutionPort.amendStopLoss(new AmendStopLossCommand(
                config.brokerClientId(), config.instrumentPairId(), config.symbol(),
                exchangeOrderId, roundedStop));
        position.setCurrentStopLoss(roundedStop);
        persistenceService.savePosition(position);
        if (stopOrder.isPresent()) {
            OrderEntity order = stopOrder.get();
            order.setStopPrice(roundedStop);
            persistenceService.saveOrder(order);
        }
    }

    StopReconciliation reconcileOrCancelActiveStop(PositionEntity position, BigDecimal triggerPrice) {
        Optional<OrderEntity> stopOrder = persistenceService.loadStopOrder(position.getId());
        if (stopOrder.isEmpty() || stopOrder.get().getExternalOrderId() == null) {
            return StopReconciliation.PROCEED_TO_MARKET_CLOSE;
        }

        OrderEntity activeStop = stopOrder.get();
        Optional<OrderExecutionReceipt> existStopOrder = brokerExecutionPort.fetchOrderReceipt(
                config.brokerClientId(), config.instrumentPairId(), config.symbol(),
                activeStop.getExternalOrderId());

        if (existStopOrder.isPresent()) {
            OrderExecutionReceipt stopReceipt = existStopOrder.get();
            if (stopReceipt.status() == OrderStatus.FILLED) {
                return closePositionFromFilledStop(position, activeStop, stopReceipt, triggerPrice);
            }
            if (stopReceipt.status() == OrderStatus.CANCELED || stopReceipt.status() == OrderStatus.REJECTED) {
                activeStop.setStatus(OrderStatus.CANCELED);
                persistenceService.saveOrder(activeStop);
                return StopReconciliation.PROCEED_TO_MARKET_CLOSE;
            }
        }

        brokerExecutionPort.cancelOrder(config.brokerClientId(), config.instrumentPairId(),
                activeStop.getExternalOrderId());
        activeStop.setStatus(OrderStatus.CANCELED);
        persistenceService.saveOrder(activeStop);
        return StopReconciliation.PROCEED_TO_MARKET_CLOSE;
    }

    private StopReconciliation closePositionFromFilledStop(PositionEntity position,
                                                             OrderEntity activeStop,
                                                             OrderExecutionReceipt stopReceipt,
                                                             BigDecimal triggerPrice) {
        activeStop.setStatus(OrderStatus.FILLED);
        if (stopReceipt.filledQuantity() != null && stopReceipt.filledQuantity().signum() > 0) {
            activeStop.setFilledQuantity(stopReceipt.filledQuantity());
        }
        if (stopReceipt.avgFillPrice() != null && stopReceipt.avgFillPrice().signum() > 0) {
            activeStop.setAvgFillPrice(stopReceipt.avgFillPrice());
        }
        if (stopReceipt.commission() != null) {
            activeStop.setCommission(stopReceipt.commission());
        }
        if (stopReceipt.commissionAsset() != null) {
            activeStop.setCommissionCurrency(stopReceipt.commissionAsset());
        }
        persistenceService.saveOrder(activeStop);

        PositionEntity freshPosition = persistenceService.loadPositionById(position.getId())
                .orElse(position);
        if (freshPosition.getStatus() == PositionStatus.CLOSED) {
            return StopReconciliation.ALREADY_CLOSED;
        }

        BigDecimal closePrice = (stopReceipt.avgFillPrice() != null && stopReceipt.avgFillPrice().signum() > 0)
                ? stopReceipt.avgFillPrice()
                : (activeStop.getStopPrice() != null ? activeStop.getStopPrice() : triggerPrice);

        BigDecimal entry = freshPosition.getAvgEntryPrice();
        BigDecimal realizedPnl = freshPosition.getSide() == PositionSide.LONG
                ? closePrice.subtract(entry).multiply(freshPosition.getQuantity())
                : entry.subtract(closePrice).multiply(freshPosition.getQuantity());
        BigDecimal exitFee = nonNullOrZero(stopReceipt.commission());
        BigDecimal prevCommission = nonNullOrZero(freshPosition.getTotalCommission());
        BigDecimal totalCommission = prevCommission.add(exitFee);

        freshPosition.setStatus(PositionStatus.CLOSED);
        freshPosition.setClosedAt(Instant.now());
        freshPosition.setTotalCommission(totalCommission);
        freshPosition.setRealizedPnl(realizedPnl.subtract(totalCommission));
        persistenceService.savePosition(freshPosition);
        return StopReconciliation.CLOSED_BY_STOP;
    }

    private BigDecimal calculateTrailingStop(PositionSide side) {
        StrategyIndicatorConfig stopConfig = config.indicators().stream()
                .filter(indicator -> indicator.role() == IndicatorRole.TRAILING_STOP)
                .findFirst()
                .orElseThrow(() -> new OrderSizingException(PositionSizer.INVALID_STOP_MESSAGE));
        TrailingStopIndicator indicator = indicatorRegistry
                .getTrailingStopIndicator(stopConfig.indicatorCode().name())
                .orElseThrow(() -> new OrderSizingException(PositionSizer.INVALID_STOP_MESSAGE));
        return indicator.calculateStopLoss(activeBufferSupplier.get().series(), side, stopConfig.params())
                .orElseThrow(() -> new OrderSizingException(PositionSizer.INVALID_STOP_MESSAGE));
    }

    private BigDecimal roundStop(BigDecimal stop, PositionSide side) {
        RoundingMode rounding = side == PositionSide.LONG ? RoundingMode.DOWN : RoundingMode.UP;
        BigDecimal units = stop.divide(config.tickSize(), 0, rounding);
        return units.multiply(config.tickSize());
    }

    private OrderEntity createStopOrderEntity(PositionEntity position,
                                              PlaceOrderCommand command,
                                              OrderExecutionReceipt receipt,
                                              BigDecimal roundedStop) {
        OrderEntity stopOrder = new OrderEntity();
        stopOrder.setBrokerClientId(config.brokerClientId());
        stopOrder.setInstrumentPairId(config.instrumentPairId());
        stopOrder.setPositionId(position.getId());
        stopOrder.setAlgotradingId(config.algotradingId());
        stopOrder.setExternalOrderId(receipt.exchangeOrderId());
        stopOrder.setClientOrderId(command.clientOrderId());
        stopOrder.setSide(command.side());
        stopOrder.setOrderType(OrderType.STOP);
        stopOrder.setTimeInForce(TimeInForce.GTC);
        stopOrder.setOutsideRth(false);
        stopOrder.setQuantity(position.getQuantity());
        stopOrder.setFilledQuantity(nonNullOrZero(receipt.filledQuantity()));
        stopOrder.setStopPrice(roundedStop);
        stopOrder.setAvgFillPrice(receipt.avgFillPrice());
        stopOrder.setCommission(nonNullOrZero(receipt.commission()));
        stopOrder.setCommissionCurrency(receipt.commissionAsset());
        stopOrder.setStatus(receipt.status());
        stopOrder.setRejectReason(receipt.rejectReason());
        return stopOrder;
    }

    private static BigDecimal nonNullOrZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
