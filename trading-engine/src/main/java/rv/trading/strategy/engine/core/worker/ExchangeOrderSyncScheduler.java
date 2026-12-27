package rv.trading.strategy.engine.core.worker;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.OrderStatus;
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
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Component
public class ExchangeOrderSyncScheduler {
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
        List<AlgotradingRuntimeConfig> activeConfigs;
        try {
            activeConfigs = runtimeConfigPort.loadActiveConfigs();
        } catch (RuntimeException exception) {
            log.warn("Order sync could not load active configurations", exception);
            return;
        }
        Set<Long> protectionRequested = new HashSet<>();
        for (OrderEntity order : persistenceService.loadActiveOrders()) {
            if (order.getExternalOrderId() == null || order.getExternalOrderId().isBlank()) {
                continue;
            }
            try {
                String symbol = resolveSymbol(order, activeConfigs);
                if (symbol == null) {
                    continue;
                }
                Optional<OrderExecutionReceipt> receiptOpt = brokerExecutionPort.fetchOrderReceipt(
                        order.getBrokerClientId(), order.getInstrumentPairId(),
                        symbol, order.getExternalOrderId());
                if (receiptOpt.isEmpty()) {
                    continue;
                }
                applyReceipt(order, receiptOpt.get(), symbol, protectionRequested);
            } catch (RuntimeException exception) {
                log.warn("Order sync failed for orderId={}", order.getExternalOrderId(), exception);
            }
        }
        ensureMissingProtectiveStops(activeConfigs, protectionRequested);
    }

    private void ensureMissingProtectiveStops(List<AlgotradingRuntimeConfig> activeConfigs,
                                              Set<Long> protectionRequested) {
        for (AlgotradingRuntimeConfig config : activeConfigs) {
            if (config.exitMode() != ExitMode.TRAILING_STOP && config.exitMode() != ExitMode.HYBRID) {
                continue;
            }
            try {
                for (PositionEntity position : persistenceService.loadOpenPositions(config.algotradingId())) {
                    ensureProtectiveStop(config.algotradingId(), position, protectionRequested);
                }
            } catch (RuntimeException exception) {
                log.warn("Protective stop check failed for algotradingId={}", config.algotradingId(), exception);
            }
        }
    }

    private void ensureProtectiveStop(long algotradingId, PositionEntity position, Set<Long> protectionRequested) {
        try {
            if (!protectionRequested.contains(position.getId())
                    && persistenceService.loadStopOrder(position.getId()).isEmpty()) {
                workerManager.ensureStopLossForOpenPosition(algotradingId, position.getId());
            }
        } catch (RuntimeException exception) {
            log.warn("Protective stop check failed for algotradingId={}, positionId={}",
                    algotradingId, position.getId(), exception);
        }
    }

    private void applyReceipt(OrderEntity order, OrderExecutionReceipt receipt, String symbol,
                              Set<Long> protectionRequested) {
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
        if (receipt.status() == OrderStatus.FILLED && order.getOrderType() == OrderType.MARKET
                && order.getPositionId() == null) {
            order = persistenceService.completeDeferredOpen(order, symbol);
            workerManager.ensureStopLossForOpenPosition(order.getAlgotradingId(), order.getPositionId());
            protectionRequested.add(order.getPositionId());
            return;
        }
        order = persistenceService.saveOrder(order);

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
        }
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
        BigDecimal prevCommission = position.getTotalCommission() == null
                ? BigDecimal.ZERO
                : position.getTotalCommission();
        BigDecimal totalCommission = prevCommission.add(fee);
        BigDecimal netRealizedPnl = realizedPnl.subtract(totalCommission);
        position.setStatus(PositionStatus.CLOSED);
        position.setClosedAt(Instant.now());
        position.setTotalCommission(totalCommission);
        position.setRealizedPnl(netRealizedPnl);
        persistenceService.savePosition(position);
        log.info("Position closed by exchange order: positionId={}, side={}, exitPrice={}, realizedPnl={}",
                position.getId(), position.getSide(), exitPrice, netRealizedPnl);
    }

    private static BigDecimal nonNullOrZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String resolveSymbol(OrderEntity order, List<AlgotradingRuntimeConfig> activeConfigs) {
        return activeConfigs.stream()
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
