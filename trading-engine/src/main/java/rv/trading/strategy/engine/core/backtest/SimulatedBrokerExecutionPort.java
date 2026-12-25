package rv.trading.strategy.engine.core.backtest;

import lombok.RequiredArgsConstructor;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.engine.core.port.execution.AmendStopLossCommand;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import rv.trading.strategy.engine.core.port.execution.PlaceOrderCommand;
import rv.trading.strategy.engine.persistence.entity.OrderEntity;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Optional;

@RequiredArgsConstructor
public class SimulatedBrokerExecutionPort implements BrokerExecutionPort {

    private final BacktestOrderLedger ledger;

    private final BigDecimal feeRatePercent;

    private final BigDecimal slippagePercent;

    private BigDecimal currentMarketPrice = BigDecimal.ZERO;

    public void updateMarketPrice(BigDecimal price) {
        if (price != null && price.signum() > 0) {
            this.currentMarketPrice = price;
        }
    }

    @Override
    public BigDecimal getAvailableBalance(long brokerClientId, long instrumentPairId) {
        return ledger.getBalance().max(BigDecimal.ZERO);
    }

    @Override
    public OrderExecutionReceipt placeOrder(PlaceOrderCommand command) {
        String exchangeOrderId = ledger.nextExternalOrderId();
        if (command.orderType() == OrderType.STOP) {
            return new OrderExecutionReceipt(
                    exchangeOrderId,
                    OrderStatus.OPEN,
                    BigDecimal.ZERO,
                    null,
                    BigDecimal.ZERO,
                    BacktestConstants.COMMISSION_ASSET,
                    null
            );
        }

        BigDecimal basePrice = command.price() != null && command.price().signum() > 0
                ? command.price()
                : currentMarketPrice;
        BigDecimal fillPrice = applySlippage(basePrice, command.side());
        BigDecimal commission = calculateCommission(fillPrice, command.quantity());
        return new OrderExecutionReceipt(
                exchangeOrderId,
                OrderStatus.FILLED,
                command.quantity(),
                fillPrice,
                commission,
                BacktestConstants.COMMISSION_ASSET,
                null
        );
    }

    @Override
    public void amendStopLoss(AmendStopLossCommand command) {
        if (command.exchangeOrderId() == null) {
            return;
        }
        ledger.findOrderByExternalOrderId(command.exchangeOrderId()).ifPresent(order -> {
            order.setStopPrice(command.newStopPrice());
            ledger.saveOrder(order);
        });
    }

    @Override
    public void cancelOrder(long brokerClientId, long instrumentPairId, String exchangeOrderId) {
        if (exchangeOrderId == null) {
            return;
        }
        ledger.findOrderByExternalOrderId(exchangeOrderId).ifPresent(order -> {
            order.setStatus(OrderStatus.CANCELED);
            ledger.saveOrder(order);
        });
    }

    @Override
    public Optional<OrderExecutionReceipt> fetchOrderReceipt(
            long brokerClientId,
            long instrumentPairId,
            String symbol,
            String exchangeOrderId
    ) {
        return ledger.findOrderByExternalOrderId(exchangeOrderId)
                .map(order -> new OrderExecutionReceipt(
                        order.getExternalOrderId(),
                        order.getStatus(),
                        order.getFilledQuantity(),
                        order.getAvgFillPrice(),
                        order.getCommission(),
                        order.getCommissionCurrency(),
                        order.getRejectReason()
                ));
    }

    public boolean evaluateStopTrigger(
            long brokerClientId,
            long instrumentPairId,
            BigDecimal tickPrice,
            Instant timestamp
    ) {
        Optional<PositionEntity> openPositionOpt = ledger.findOpenPosition(brokerClientId, instrumentPairId);
        if (openPositionOpt.isEmpty()) {
            return false;
        }
        PositionEntity position = openPositionOpt.get();
        Optional<OrderEntity> stopOrderOpt = ledger.findActiveStopOrder(position.getId());
        if (stopOrderOpt.isEmpty()) {
            return false;
        }
        OrderEntity stopOrder = stopOrderOpt.get();
        BigDecimal stopPrice = stopOrder.getStopPrice();
        if (stopPrice == null || !isStopTriggered(position.getSide(), tickPrice, stopPrice)) {
            return false;
        }

        OrderSide exitSide = position.getSide() == PositionSide.LONG ? OrderSide.SELL : OrderSide.BUY;
        BigDecimal fillPrice = applySlippage(stopPrice, exitSide);
        BigDecimal exitCommission = calculateCommission(fillPrice, position.getQuantity());
        stopOrder.setStatus(OrderStatus.FILLED);
        stopOrder.setFilledQuantity(position.getQuantity());
        stopOrder.setAvgFillPrice(fillPrice);
        stopOrder.setCommission(exitCommission);
        stopOrder.setCommissionCurrency(BacktestConstants.COMMISSION_ASSET);
        ledger.saveOrder(stopOrder);

        closePosition(position, fillPrice, exitCommission, timestamp, BacktestExitReason.TRAILING_STOP);
        return true;
    }

    public void closeOpenPositionAtEnd(
            long brokerClientId,
            long instrumentPairId,
            BigDecimal lastClosePrice,
            Instant timestamp
    ) {
        Optional<PositionEntity> openPositionOpt = ledger.findOpenPosition(brokerClientId, instrumentPairId);
        if (openPositionOpt.isEmpty()) {
            return;
        }
        PositionEntity position = openPositionOpt.get();
        ledger.findActiveStopOrder(position.getId()).ifPresent(stopOrder -> {
            stopOrder.setStatus(OrderStatus.CANCELED);
            ledger.saveOrder(stopOrder);
        });
        OrderSide exitSide = position.getSide() == PositionSide.LONG ? OrderSide.SELL : OrderSide.BUY;
        BigDecimal fillPrice = applySlippage(lastClosePrice, exitSide);
        BigDecimal exitCommission = calculateCommission(fillPrice, position.getQuantity());
        closePosition(position, fillPrice, exitCommission, timestamp, BacktestExitReason.END_OF_BACKTEST);
    }

    private void closePosition(
            PositionEntity position,
            BigDecimal fillPrice,
            BigDecimal exitCommission,
            Instant timestamp,
            BacktestExitReason exitReason
    ) {
        BigDecimal entry = position.getAvgEntryPrice();
        BigDecimal grossPnl = position.getSide() == PositionSide.LONG
                ? fillPrice.subtract(entry).multiply(position.getQuantity())
                : entry.subtract(fillPrice).multiply(position.getQuantity());
        BigDecimal entryCommission = position.getTotalCommission() == null
                ? BigDecimal.ZERO
                : position.getTotalCommission();
        BigDecimal totalCommission = entryCommission.add(exitCommission);

        position.setStatus(PositionStatus.CLOSED);
        position.setClosedAt(timestamp);
        position.setTotalCommission(totalCommission);
        position.setRealizedPnl(grossPnl.subtract(totalCommission));
        ledger.setPendingExitReason(exitReason);
        ledger.savePosition(position);
    }

    private static boolean isStopTriggered(PositionSide side, BigDecimal price, BigDecimal stopPrice) {
        if (side == PositionSide.LONG) {
            return price.compareTo(stopPrice) <= 0;
        }
        return price.compareTo(stopPrice) >= 0;
    }

    private BigDecimal applySlippage(BigDecimal price, OrderSide side) {
        if (price == null || slippagePercent == null || slippagePercent.signum() == 0) {
            return price;
        }
        BigDecimal slippageFraction = slippagePercent.divide(
                BacktestConstants.HUNDRED, BacktestConstants.CALCULATION_SCALE, RoundingMode.HALF_UP);
        BigDecimal multiplier = side == OrderSide.BUY
                ? BigDecimal.ONE.add(slippageFraction)
                : BigDecimal.ONE.subtract(slippageFraction);
        return price.multiply(multiplier).setScale(BacktestConstants.PRICE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateCommission(BigDecimal price, BigDecimal quantity) {
        if (price == null || quantity == null || feeRatePercent == null || feeRatePercent.signum() == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal notional = price.multiply(quantity);
        return notional.multiply(feeRatePercent)
                .divide(BacktestConstants.HUNDRED, BacktestConstants.PRICE_SCALE, RoundingMode.HALF_UP);
    }
}
