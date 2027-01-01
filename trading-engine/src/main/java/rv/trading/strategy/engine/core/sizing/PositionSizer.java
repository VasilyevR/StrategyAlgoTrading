package rv.trading.strategy.engine.core.sizing;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.ta4j.core.BarSeries;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;
import rv.trading.strategy.engine.core.indicator.TrailingStopIndicator;
import rv.trading.strategy.engine.core.port.execution.AccountMarginSnapshot;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Component
public class PositionSizer {
    public static final String ZERO_QUANTITY_MESSAGE = "Calculated quantity must be greater than zero";
    public static final String INVALID_STOP_MESSAGE = "Trailing stop-loss distance is invalid";
    public static final String BELOW_MIN_ORDER_QTY_MESSAGE = "Calculated quantity is below the minimum order quantity";
    public static final String ABOVE_MAX_ORDER_QTY_MESSAGE = "Calculated quantity exceeds the maximum order quantity";
    public static final String BELOW_MIN_NOTIONAL_MESSAGE = "Calculated order value is below the minimum notional value";

    private final BrokerExecutionPort brokerExecutionPort;
    private final IndicatorRegistry indicatorRegistry;
    private final AccountMarginGuard accountMarginGuard;

    public PositionSizer(BrokerExecutionPort brokerExecutionPort, IndicatorRegistry indicatorRegistry) {
        this(brokerExecutionPort, indicatorRegistry, new AccountMarginGuard());
    }

    @Autowired
    public PositionSizer(BrokerExecutionPort brokerExecutionPort,
                         IndicatorRegistry indicatorRegistry,
                         AccountMarginGuard accountMarginGuard) {
        this.brokerExecutionPort = brokerExecutionPort;
        this.indicatorRegistry = indicatorRegistry;
        this.accountMarginGuard = accountMarginGuard;
    }

    public BigDecimal calculateQuantity(AlgotradingRuntimeConfig config, BarSeries series, PositionSide side,
                                        BigDecimal entryPrice) {
        boolean riskPercent = config.sizingMode() == SizingMode.RISK_PERCENT;
        BigDecimal quantity;
        AccountMarginSnapshot snapshot = null;
        if (config.sizingMode() == SizingMode.FIXED_VOLUME) {
            quantity = floorToStep(config.orderVolume(), config.stepSize(), false);
        } else if (riskPercent) {
            StrategyIndicatorConfig stopConfig = config.indicators().stream()
                    .filter(indicator -> indicator.role() == IndicatorRole.TRAILING_STOP)
                    .findFirst()
                    .orElseThrow(() -> new OrderSizingException(INVALID_STOP_MESSAGE));
            TrailingStopIndicator stopIndicator = indicatorRegistry
                    .getTrailingStopIndicator(stopConfig.indicatorCode().name())
                    .orElseThrow(() -> new OrderSizingException(INVALID_STOP_MESSAGE));
            BigDecimal stopPrice = stopIndicator.calculateStopLoss(series, side, stopConfig.params())
                    .orElseThrow(() -> new OrderSizingException(INVALID_STOP_MESSAGE));
            if (side == PositionSide.LONG && stopPrice.compareTo(entryPrice) >= 0) {
                throw new OrderSizingException(INVALID_STOP_MESSAGE);
            }
            if (side == PositionSide.SHORT && stopPrice.compareTo(entryPrice) <= 0) {
                throw new OrderSizingException(INVALID_STOP_MESSAGE);
            }
            BigDecimal distance = entryPrice.subtract(stopPrice).abs();
            if (distance.signum() <= 0) {
                throw new OrderSizingException(INVALID_STOP_MESSAGE);
            }
            snapshot = brokerExecutionPort.getAccountMarginSnapshot(
                    config.brokerClientId(), config.instrumentPairId());
            if (snapshot == null) {
                throw new OrderSizingException(ZERO_QUANTITY_MESSAGE, true);
            }
            BigDecimal riskBaseBalance = snapshot.totalMarginBalance() != null
                    ? snapshot.totalMarginBalance()
                    : snapshot.availableBalance();
            if (riskBaseBalance == null || riskBaseBalance.signum() <= 0) {
                throw new OrderSizingException(ZERO_QUANTITY_MESSAGE, true);
            }
            BigDecimal riskAmount = riskBaseBalance.multiply(config.orderVolume()).divide(
                    BigDecimal.valueOf(100), 12, RoundingMode.HALF_UP);
            BigDecimal rawQty = riskAmount.divide(distance, 12, RoundingMode.HALF_UP);
            if (config.maxOrderQty() != null) {
                rawQty = rawQty.min(config.maxOrderQty());
            }
            quantity = floorToStep(rawQty, config.stepSize(), true);
        } else {
            throw new OrderSizingException(ZERO_QUANTITY_MESSAGE);
        }
        if (quantity.signum() <= 0) {
            throw new OrderSizingException(ZERO_QUANTITY_MESSAGE, riskPercent);
        }
        validateConfiguredLimits(config, quantity, entryPrice, riskPercent);
        if (riskPercent) {
            accountMarginGuard.validateMargin(config, snapshot, quantity, entryPrice);
        } else if (accountMarginGuard.hasConfiguredLimits(config)) {
            AccountMarginSnapshot fixedSnapshot = brokerExecutionPort.getAccountMarginSnapshot(
                    config.brokerClientId(), config.instrumentPairId());
            if (fixedSnapshot == null) {
                throw new OrderSizingException(ZERO_QUANTITY_MESSAGE, true);
            }
            accountMarginGuard.validateMargin(config, fixedSnapshot, quantity, entryPrice);
        }
        return quantity;
    }

    private static void validateConfiguredLimits(AlgotradingRuntimeConfig config, BigDecimal quantity,
                                                 BigDecimal entryPrice, boolean skippable) {
        if (config.minOrderQty() != null && quantity.compareTo(config.minOrderQty()) < 0) {
            throw new OrderSizingException(BELOW_MIN_ORDER_QTY_MESSAGE, skippable);
        }
        if (config.maxOrderQty() != null && quantity.compareTo(config.maxOrderQty()) > 0) {
            throw new OrderSizingException(ABOVE_MAX_ORDER_QTY_MESSAGE);
        }
        if (config.minNotionalValue() != null && entryPrice != null
                && quantity.multiply(entryPrice).compareTo(config.minNotionalValue()) < 0) {
            throw new OrderSizingException(BELOW_MIN_NOTIONAL_MESSAGE, skippable);
        }
    }

    private static BigDecimal floorToStep(BigDecimal value, BigDecimal stepSize, boolean skippable) {
        if (value == null || stepSize == null || stepSize.signum() <= 0) {
            throw new OrderSizingException(ZERO_QUANTITY_MESSAGE, skippable);
        }
        BigDecimal units = value.divide(stepSize, 0, RoundingMode.DOWN);
        BigDecimal quantity = units.multiply(stepSize);
        if (quantity.signum() <= 0) {
            throw new OrderSizingException(ZERO_QUANTITY_MESSAGE, skippable);
        }
        return quantity;
    }
}
