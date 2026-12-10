package rv.trading.strategy.engine.core.worker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import rv.trading.strategy.engine.persistence.entity.OrderEntity;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

@Component
public class ExchangeOrderSyncScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(ExchangeOrderSyncScheduler.class);

    private final WorkerPersistenceService persistenceService;
    private final BrokerExecutionPort brokerExecutionPort;
    private final RuntimeConfigPort runtimeConfigPort;

    private final AlgotradingWorkerManager workerManager;

    public ExchangeOrderSyncScheduler(WorkerPersistenceService persistenceService,
                                      BrokerExecutionPort brokerExecutionPort,
                                      RuntimeConfigPort runtimeConfigPort,
                                      AlgotradingWorkerManager workerManager) {
        this.persistenceService = persistenceService;
        this.brokerExecutionPort = brokerExecutionPort;
        this.runtimeConfigPort = runtimeConfigPort;
        this.workerManager = workerManager;
    }

    @Scheduled(fixedDelayString = "${trading-engine.order-sync-interval-millis:5000}")
    public void syncActiveOrders() {
        for (OrderEntity order : persistenceService.loadActiveOrders()) {
            if (order.getExternalOrderId() == null || order.getExternalOrderId().isBlank()) {
                continue;
            }
            String symbol = resolveSymbol(order);
            if (symbol == null) {
                continue;
            }
            try {
                Optional<OrderExecutionReceipt> receiptOpt = brokerExecutionPort.fetchOrderReceipt(
                        order.getBrokerClientId(), order.getInstrumentPairId(),
                        symbol, order.getExternalOrderId());
                if (receiptOpt.isEmpty()) {
                    continue;
                }
                applyReceipt(order, receiptOpt.get(), symbol);
            } catch (RuntimeException exception) {
                LOGGER.debug("Order sync skipped for orderId={}: {}",
                        order.getExternalOrderId(), exception.getMessage());
            }
        }
    }

    private void applyReceipt(OrderEntity order, OrderExecutionReceipt receipt, String symbol) {
        if (receipt.status() == OrderStatus.OPEN
                || (receipt.status() == order.getStatus() && receipt.status() != OrderStatus.FILLED)) {
            return;
        }
        order.setStatus(receipt.status());
        if (receipt.filledQuantity() != null && receipt.filledQuantity().signum() > 0) {
            order.setFilledQuantity(receipt.filledQuantity());
        }
        if (receipt.avgFillPrice() != null && receipt.avgFillPrice().signum() > 0) {
            order.setAvgFillPrice(receipt.avgFillPrice());
        }
        if (receipt.commission() != null) {
            order.setCommission(receipt.commission());
        }
        if (receipt.commissionAsset() != null) {
            order.setCommissionCurrency(receipt.commissionAsset());
        }
        if (receipt.rejectReason() != null) {
            order.setRejectReason(receipt.rejectReason());
        }
        persistenceService.saveOrder(order);

        if (receipt.status() != OrderStatus.FILLED) {
            return;
        }
        if (order.getOrderType() == OrderType.STOP) {
            closePosition(order, receipt.avgFillPrice(), order.getStopPrice(), receipt.commission());
            return;
        }
        if (order.getOrderType() != OrderType.MARKET) {
            return;
        }
        if (order.getPositionId() != null) {
            closePosition(order, order.getAvgFillPrice(), null, order.getCommission());
            persistenceService.markSignalExecuted(order.getSignalId());
            return;
        }
        openPositionForDeferredOrder(order, symbol);
        persistenceService.markSignalExecuted(order.getSignalId());
    }

    private void closePosition(OrderEntity order, BigDecimal fillPrice, BigDecimal fallbackPrice,
                               BigDecimal commission) {
        Optional<PositionEntity> positionOpt = persistenceService.loadPositionById(order.getPositionId());
        if (positionOpt.isEmpty() || positionOpt.get().getStatus() != PositionStatus.OPEN) {
            return;
        }
        PositionEntity position = positionOpt.get();
        BigDecimal exitPrice = fillPrice != null && fillPrice.signum() > 0 ? fillPrice : fallbackPrice;
        BigDecimal realizedPnl = BigDecimal.ZERO;
        if (exitPrice != null && position.getAvgEntryPrice() != null) {
            realizedPnl = position.getSide() == PositionSide.LONG
                    ? exitPrice.subtract(position.getAvgEntryPrice()).multiply(position.getQuantity())
                    : position.getAvgEntryPrice().subtract(exitPrice).multiply(position.getQuantity());
        }
        BigDecimal fee = nonNullOrZero(commission);
        position.setStatus(PositionStatus.CLOSED);
        position.setClosedAt(Instant.now());
        position.setRealizedPnl(realizedPnl);
        BigDecimal prevCommission = position.getTotalCommission() == null
                ? BigDecimal.ZERO
                : position.getTotalCommission();
        position.setTotalCommission(prevCommission.add(fee));
        persistenceService.savePosition(position);
        LOGGER.info("Position closed by exchange order: positionId={}, side={}, exitPrice={}, realizedPnl={}",
                position.getId(), position.getSide(), exitPrice, realizedPnl);
    }

    private void openPositionForDeferredOrder(OrderEntity order, String symbol) {
        PositionEntity position = persistenceService.loadOpenPosition(
                        order.getBrokerClientId(), order.getInstrumentPairId())
                .orElseGet(() -> createPositionForDeferredOrder(order, symbol));
        order.setPositionId(position.getId());
        persistenceService.saveOrder(order);
        workerManager.ensureStopLossForOpenPosition(order.getAlgotradingId(), position.getId());
    }

    private PositionEntity createPositionForDeferredOrder(OrderEntity order, String symbol) {
        PositionEntity position = new PositionEntity();
        position.setBrokerClientId(order.getBrokerClientId());
        position.setInstrumentPairId(order.getInstrumentPairId());
        position.setSide(order.getSide() == OrderSide.BUY ? PositionSide.LONG : PositionSide.SHORT);
        position.setStatus(PositionStatus.OPEN);
        BigDecimal filledQuantity = order.getFilledQuantity();
        position.setQuantity(filledQuantity != null && filledQuantity.signum() > 0
                ? filledQuantity
                : order.getQuantity());
        position.setAvgEntryPrice(order.getAvgFillPrice());
        position.setRealizedPnl(BigDecimal.ZERO);
        position.setTotalCommission(nonNullOrZero(order.getCommission()));
        position.setCurrency(symbol);
        return persistenceService.savePosition(position);
    }

    private static BigDecimal nonNullOrZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String resolveSymbol(OrderEntity order) {
        return runtimeConfigPort.loadActiveConfigs().stream()
                .filter(cfg -> cfg.instrumentPairId() == order.getInstrumentPairId())
                .map(AlgotradingRuntimeConfig::symbol)
                .findFirst()
                .orElseGet(() -> resolveInactiveSymbol(order));
    }

    private String resolveInactiveSymbol(OrderEntity order) {
        if (order.getAlgotradingId() != null) {
            Optional<String> symbol = runtimeConfigPort.loadConfig(order.getAlgotradingId())
                    .map(AlgotradingRuntimeConfig::symbol);
            if (symbol.isPresent()) {
                return symbol.get();
            }
        }
        return persistenceService.loadPositionById(order.getPositionId())
                .map(PositionEntity::getCurrency)
                .orElse(null);
    }
}
