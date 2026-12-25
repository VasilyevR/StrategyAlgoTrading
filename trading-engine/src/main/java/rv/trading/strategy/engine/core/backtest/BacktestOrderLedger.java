package rv.trading.strategy.engine.core.backtest;

import lombok.Getter;
import rv.trading.strategy.contracts.dto.internal.BacktestTradeView;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.engine.persistence.entity.OrderEntity;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;
import rv.trading.strategy.engine.persistence.entity.SignalEntity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

public class BacktestOrderLedger {

    private final AtomicLong positionIdSequence = new AtomicLong(1L);

    private final AtomicLong orderIdSequence = new AtomicLong(1L);

    private final AtomicLong externalOrderIdSequence = new AtomicLong(1L);

    private final AtomicLong signalIdSequence = new AtomicLong(1L);

    private final Map<Long, PositionEntity> positionsById = new HashMap<>();

    private final Map<Long, OrderEntity> ordersById = new HashMap<>();

    private final Map<String, OrderEntity> ordersByClientOrderId = new HashMap<>();

    private final Map<String, OrderEntity> ordersByExternalOrderId = new HashMap<>();

    private final Map<Long, SignalEntity> signalsById = new HashMap<>();

    private final List<SignalEntity> signals = new ArrayList<>();

    private final List<BacktestTradeView> closedTrades = new ArrayList<>();

    private final Set<Long> recordedClosedPositionIds = new HashSet<>();

    private final List<BigDecimal> equityCurve = new ArrayList<>();

    private final BacktestClock clock;

    private final BacktestRuntimeConfigPort runtimeConfigPort;

    private final BigDecimal initialBalance;

    @Getter
    private BigDecimal balance;

    private TimeframeCode activePositionTimeframe;

    private Instant activePositionOpenedAt;

    private BacktestExitReason pendingExitReason = BacktestExitReason.SIGNAL_CLOSE;

    public BacktestOrderLedger(
            BigDecimal initialBalance,
            BacktestClock clock,
            BacktestRuntimeConfigPort runtimeConfigPort
    ) {
        this.initialBalance = initialBalance;
        this.balance = initialBalance;
        this.clock = clock;
        this.runtimeConfigPort = runtimeConfigPort;
        this.equityCurve.add(initialBalance);
    }

    public PositionEntity savePosition(PositionEntity position) {
        boolean isNew = position.getId() == null;
        if (isNew) {
            position.setId(positionIdSequence.getAndIncrement());
            if (position.getOpenedAt() == null) {
                position.setOpenedAt(clock.instant());
            }
            activePositionTimeframe = runtimeConfigPort.getActiveTimeframe();
            activePositionOpenedAt = clock.instant();
            pendingExitReason = BacktestExitReason.SIGNAL_CLOSE;
        }
        boolean justClosed = position.getStatus() == PositionStatus.CLOSED
                && !recordedClosedPositionIds.contains(position.getId());
        positionsById.put(position.getId(), position);
        if (justClosed) {
            recordClosedTrade(position);
        }
        return position;
    }

    public Optional<PositionEntity> findOpenPosition(long brokerClientId, long instrumentPairId) {
        return positionsById.values().stream()
                .filter(p -> p.getBrokerClientId() == brokerClientId)
                .filter(p -> p.getInstrumentPairId() == instrumentPairId)
                .filter(p -> p.getStatus() == PositionStatus.OPEN)
                .findFirst();
    }

    public Optional<PositionEntity> findPositionById(Long positionId) {
        if (positionId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(positionsById.get(positionId));
    }

    public OrderEntity saveOrder(OrderEntity order) {
        if (order.getId() == null) {
            order.setId(orderIdSequence.getAndIncrement());
        }
        ordersById.put(order.getId(), order);
        if (order.getClientOrderId() != null && !order.getClientOrderId().isBlank()) {
            ordersByClientOrderId.put(order.getClientOrderId(), order);
        }
        if (order.getExternalOrderId() != null && !order.getExternalOrderId().isBlank()) {
            ordersByExternalOrderId.put(order.getExternalOrderId(), order);
        }
        return order;
    }

    public Optional<OrderEntity> findOrderByClientOrderId(String clientOrderId) {
        if (clientOrderId == null || clientOrderId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(ordersByClientOrderId.get(clientOrderId));
    }

    public Optional<OrderEntity> findOrderByExternalOrderId(String externalOrderId) {
        if (externalOrderId == null || externalOrderId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(ordersByExternalOrderId.get(externalOrderId));
    }

    public Optional<OrderEntity> findActiveStopOrder(Long positionId) {
        if (positionId == null) {
            return Optional.empty();
        }
        return ordersById.values().stream()
                .filter(o -> positionId.equals(o.getPositionId()))
                .filter(o -> o.getOrderType() == OrderType.STOP)
                .filter(o -> o.getStatus() == OrderStatus.OPEN || o.getStatus() == OrderStatus.PENDING_SUBMIT
                        || o.getStatus() == OrderStatus.PRE_SUBMITTED || o.getStatus() == OrderStatus.PARTIALLY_FILLED)
                .findFirst();
    }

    public boolean hasActiveNonStopOrders(long brokerClientId, long instrumentPairId) {
        return ordersById.values().stream()
                .filter(o -> o.getBrokerClientId() == brokerClientId)
                .filter(o -> o.getInstrumentPairId() == instrumentPairId)
                .filter(o -> o.getOrderType() != OrderType.STOP)
                .anyMatch(o -> o.getStatus() == OrderStatus.OPEN || o.getStatus() == OrderStatus.PENDING_SUBMIT
                        || o.getStatus() == OrderStatus.PRE_SUBMITTED || o.getStatus() == OrderStatus.PARTIALLY_FILLED);
    }

    public SignalEntity saveSignal(SignalEntity signal) {
        if (signal.getId() == null) {
            signal.setId(signalIdSequence.getAndIncrement());
            signals.add(signal);
        }
        signalsById.put(signal.getId(), signal);
        return signal;
    }

    public Optional<SignalEntity> findSignalById(Long signalId) {
        if (signalId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(signalsById.get(signalId));
    }

    public List<SignalEntity> getSignals() {
        return List.copyOf(signals);
    }

    public List<BacktestTradeView> getClosedTrades() {
        return List.copyOf(closedTrades);
    }

    public List<BigDecimal> getEquityCurve() {
        return List.copyOf(equityCurve);
    }

    public BigDecimal getInitialBalance() {
        return initialBalance;
    }

    public void setPendingExitReason(BacktestExitReason exitReason) {
        this.pendingExitReason = exitReason;
    }

    public String nextExternalOrderId() {
        return BacktestConstants.SIMULATED_ORDER_PREFIX + externalOrderIdSequence.getAndIncrement();
    }

    public void recordClosedTrade(PositionEntity position) {
        if (position.getId() != null && !recordedClosedPositionIds.add(position.getId())) {
            return;
        }
        BigDecimal netPnl = nonNullOrZero(position.getRealizedPnl());
        BigDecimal commission = nonNullOrZero(position.getTotalCommission());
        BigDecimal grossPnl = netPnl.add(commission);
        BigDecimal entryPrice = nonNullOrZero(position.getAvgEntryPrice());
        BigDecimal quantity = nonNullOrZero(position.getQuantity());
        BigDecimal exitPrice = computeExitPrice(position.getSide(), entryPrice, quantity, grossPnl);
        BigDecimal notional = entryPrice.multiply(quantity);
        BigDecimal returnPercent = notional.signum() > 0
                ? netPnl.multiply(BacktestConstants.HUNDRED)
                        .divide(notional, BacktestConstants.PERCENT_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        BacktestTradeView trade = new BacktestTradeView(
                position.getSide(),
                activePositionTimeframe != null ? activePositionTimeframe : runtimeConfigPort.getActiveTimeframe(),
                quantity,
                entryPrice,
                exitPrice,
                grossPnl.setScale(BacktestConstants.PRICE_SCALE, RoundingMode.HALF_UP),
                commission.setScale(BacktestConstants.PRICE_SCALE, RoundingMode.HALF_UP),
                netPnl.setScale(BacktestConstants.PRICE_SCALE, RoundingMode.HALF_UP),
                returnPercent,
                pendingExitReason.name(),
                activePositionOpenedAt != null ? activePositionOpenedAt : position.getOpenedAt(),
                clock.instant()
        );
        closedTrades.add(trade);
        balance = balance.add(netPnl);
        equityCurve.add(balance);
        activePositionTimeframe = null;
        activePositionOpenedAt = null;
        pendingExitReason = BacktestExitReason.SIGNAL_CLOSE;
    }

    private static BigDecimal computeExitPrice(
            PositionSide side,
            BigDecimal entryPrice,
            BigDecimal quantity,
            BigDecimal grossPnl
    ) {
        if (quantity.signum() <= 0) {
            return entryPrice;
        }
        BigDecimal priceDelta = grossPnl.divide(quantity, BacktestConstants.PRICE_SCALE, RoundingMode.HALF_UP);
        return side == PositionSide.LONG
                ? entryPrice.add(priceDelta)
                : entryPrice.subtract(priceDelta);
    }

    private static BigDecimal nonNullOrZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
