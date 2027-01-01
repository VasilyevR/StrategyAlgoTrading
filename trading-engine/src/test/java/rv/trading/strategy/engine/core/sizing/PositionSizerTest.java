package rv.trading.strategy.engine.core.sizing;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;
import rv.trading.strategy.engine.core.indicator.TrailingStopIndicator;
import rv.trading.strategy.engine.core.port.execution.AccountMarginSnapshot;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PositionSizerTest {

    private static final String SYMBOL = "BTCUSD";
    private static final String INDICATOR_ALIAS = "trailing-stop";
    private static final String PARAMS_FIELD = "params";

    private final BrokerExecutionPort broker = mock(BrokerExecutionPort.class);
    private final IndicatorRegistry registry = mock(IndicatorRegistry.class);
    private final TrailingStopIndicator trailingStop = mock(TrailingStopIndicator.class);
    private final BarSeries series = mock(BarSeries.class);
    private final PositionSizer sizer = new PositionSizer(broker, registry);

    @BeforeEach
    void configureTrailingIndicatorLookup() {
        when(registry.getTrailingStopIndicator(IndicatorCode.SAR.name())).thenReturn(Optional.of(trailingStop));
    }

    @Test
    void fixedVolumeRoundsDownToStepSize() {
        BigDecimal quantity = sizer.calculateQuantity(
                config(SizingMode.FIXED_VOLUME, new BigDecimal("10.77"), new BigDecimal("0.25"), List.of()),
                series, PositionSide.LONG, new BigDecimal("100"));

        assertThat(quantity).isEqualByComparingTo("10.75");
    }

    @Test
    void fixedVolumeThrowsWhenRoundedQuantityIsZero() {
        assertThatThrownBy(() -> sizer.calculateQuantity(
                config(SizingMode.FIXED_VOLUME, new BigDecimal("0.09"), new BigDecimal("0.1"), List.of()),
                series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class);
    }

    @Test
    void fixedVolumeRejectsQuantityBelowMinimumOrderQty() {
        assertThatThrownBy(() -> sizer.calculateQuantity(
                config(SizingMode.FIXED_VOLUME, new BigDecimal("10.77"), new BigDecimal("0.25"), List.of(),
                        new BigDecimal("10.76"), null, null),
                series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessage(PositionSizer.BELOW_MIN_ORDER_QTY_MESSAGE);
    }

    @Test
    void fixedVolumeRejectsQuantityAboveMaximumOrderQty() {
        assertThatThrownBy(() -> sizer.calculateQuantity(
                config(SizingMode.FIXED_VOLUME, new BigDecimal("10.77"), new BigDecimal("0.25"), List.of(),
                        null, new BigDecimal("10.5"), null),
                series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessage(PositionSizer.ABOVE_MAX_ORDER_QTY_MESSAGE);
    }

    @Test
    void fixedVolumeRejectsNotionalBelowMinimumValue() {
        assertThatThrownBy(() -> sizer.calculateQuantity(
                config(SizingMode.FIXED_VOLUME, new BigDecimal("10.77"), new BigDecimal("0.25"), List.of(),
                        null, null, new BigDecimal("1075.01")),
                series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessage(PositionSizer.BELOW_MIN_NOTIONAL_MESSAGE);
    }

    @Test
    void riskPercentUsesLongStopDistanceAndFloorsToStep() {
        when(broker.getAccountMarginSnapshot(12L, 24L))
                .thenReturn(new AccountMarginSnapshot(new BigDecimal("1000"), new BigDecimal("1000"), BigDecimal.ZERO));
        when(trailingStop.calculateStopLoss(series, PositionSide.LONG, Map.of()))
                .thenReturn(Optional.of(new BigDecimal("95")));

        BigDecimal quantity = sizer.calculateQuantity(
                config(SizingMode.RISK_PERCENT, BigDecimal.ONE, new BigDecimal("0.25"), List.of(stopIndicator())),
                series, PositionSide.LONG, new BigDecimal("100"));

        assertThat(quantity).isEqualByComparingTo("2");
        verify(broker).getAccountMarginSnapshot(12L, 24L);
    }

    @Test
    void riskPercentUsesShortStopDistanceAndFloorsToStep() {
        when(broker.getAccountMarginSnapshot(12L, 24L))
                .thenReturn(new AccountMarginSnapshot(new BigDecimal("1000"), new BigDecimal("1000"), BigDecimal.ZERO));
        when(trailingStop.calculateStopLoss(series, PositionSide.SHORT, Map.of()))
                .thenReturn(Optional.of(new BigDecimal("105")));

        BigDecimal quantity = sizer.calculateQuantity(
                config(SizingMode.RISK_PERCENT, BigDecimal.ONE, new BigDecimal("0.25"), List.of(stopIndicator())),
                series, PositionSide.SHORT, new BigDecimal("100"));

        assertThat(quantity).isEqualByComparingTo("2");
        verify(broker).getAccountMarginSnapshot(12L, 24L);
    }

    @Test
    void riskPercentCapsToMaxOrderQtyAndThrowsSkippableOnMinLimits() {
        when(broker.getAccountMarginSnapshot(12L, 24L))
                .thenReturn(new AccountMarginSnapshot(new BigDecimal("1000"), new BigDecimal("1000"), BigDecimal.ZERO));
        when(trailingStop.calculateStopLoss(series, PositionSide.LONG, Map.of()))
                .thenReturn(Optional.of(new BigDecimal("95")));

        BigDecimal capped = sizer.calculateQuantity(
                config(SizingMode.RISK_PERCENT, BigDecimal.ONE, new BigDecimal("0.25"), List.of(stopIndicator()),
                        null, new BigDecimal("1.99"), null),
                series, PositionSide.LONG, new BigDecimal("100"));
        assertThat(capped).isEqualByComparingTo("1.75");

        assertThatThrownBy(() -> sizer.calculateQuantity(
                config(SizingMode.RISK_PERCENT, BigDecimal.ONE, new BigDecimal("0.25"), List.of(stopIndicator()),
                        new BigDecimal("2.01"), null, null),
                series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessage(PositionSizer.BELOW_MIN_ORDER_QTY_MESSAGE)
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());
        assertThatThrownBy(() -> sizer.calculateQuantity(
                config(SizingMode.RISK_PERCENT, BigDecimal.ONE, new BigDecimal("0.25"), List.of(stopIndicator()),
                        null, null, new BigDecimal("200.01")),
                series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessage(PositionSizer.BELOW_MIN_NOTIONAL_MESSAGE)
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());
    }

    @Test
    void riskPercentRejectsNonPositiveBalance() {
        when(broker.getAccountMarginSnapshot(12L, 24L))
                .thenReturn(new AccountMarginSnapshot(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        when(trailingStop.calculateStopLoss(series, PositionSide.LONG, Map.of()))
                .thenReturn(Optional.of(new BigDecimal("95")));

        assertThatThrownBy(() -> sizer.calculateQuantity(
                config(SizingMode.RISK_PERCENT, BigDecimal.ONE, BigDecimal.ONE, List.of(stopIndicator())),
                series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());
    }

    @Test
    void rejectsGracefullyWhenMarginSnapshotIsNull() {
        when(broker.getAccountMarginSnapshot(12L, 24L)).thenReturn(null);
        when(trailingStop.calculateStopLoss(series, PositionSide.LONG, Map.of()))
                .thenReturn(Optional.of(new BigDecimal("95")));

        assertThatThrownBy(() -> sizer.calculateQuantity(
                config(SizingMode.RISK_PERCENT, BigDecimal.ONE, BigDecimal.ONE, List.of(stopIndicator())),
                series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessage(PositionSizer.ZERO_QUANTITY_MESSAGE)
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());
    }

    @Test
    void riskPercentRejectsMissingTrailingStop() {
        assertThatThrownBy(() -> sizer.calculateQuantity(
                config(SizingMode.RISK_PERCENT, BigDecimal.ONE, BigDecimal.ONE, List.of()),
                series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class);
    }

    @Test
    void riskPercentRejectsMissingCalculatedStop() {
        when(trailingStop.calculateStopLoss(series, PositionSide.LONG, Map.of())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sizer.calculateQuantity(
                config(SizingMode.RISK_PERCENT, BigDecimal.ONE, BigDecimal.ONE, List.of(stopIndicator())),
                series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class);
    }

    @Test
    void riskPercentRejectsStopOnOrBeyondEntryForEachSide() {
        when(trailingStop.calculateStopLoss(series, PositionSide.LONG, Map.of()))
                .thenReturn(Optional.of(new BigDecimal("100")));
        when(trailingStop.calculateStopLoss(series, PositionSide.SHORT, Map.of()))
                .thenReturn(Optional.of(new BigDecimal("100")));

        assertThatThrownBy(() -> sizer.calculateQuantity(
                config(SizingMode.RISK_PERCENT, BigDecimal.ONE, BigDecimal.ONE, List.of(stopIndicator())),
                series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class);
        assertThatThrownBy(() -> sizer.calculateQuantity(
                config(SizingMode.RISK_PERCENT, BigDecimal.ONE, BigDecimal.ONE, List.of(stopIndicator())),
                series, PositionSide.SHORT, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class);
    }

    @Test
    void riskPercentRejectsStrictlyWhenRequiredMarginExceedsAvailableBufferAndUsesTotalMarginBalanceAsRiskBase() {
        when(broker.getAccountMarginSnapshot(12L, 24L))
                .thenReturn(new AccountMarginSnapshot(new BigDecimal("1000"), new BigDecimal("400"), new BigDecimal("600")));
        when(trailingStop.calculateStopLoss(series, PositionSide.LONG, Map.of()))
                .thenReturn(Optional.of(new BigDecimal("99")));

        AlgotradingRuntimeConfig oneX = Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "brokerClientId"), 12L)
                .set(Select.field(AlgotradingRuntimeConfig.class, "instrumentPairId"), 24L)
                .set(Select.field(AlgotradingRuntimeConfig.class, "sizingMode"), SizingMode.RISK_PERCENT)
                .set(Select.field(AlgotradingRuntimeConfig.class, "orderVolume"), new BigDecimal("2"))
                .set(Select.field(AlgotradingRuntimeConfig.class, "stepSize"), new BigDecimal("0.01"))
                .set(Select.field(AlgotradingRuntimeConfig.class, "minOrderQty"), null)
                .set(Select.field(AlgotradingRuntimeConfig.class, "maxOrderQty"), null)
                .set(Select.field(AlgotradingRuntimeConfig.class, "minNotionalValue"), null)
                .set(Select.field(AlgotradingRuntimeConfig.class, "leverage"), 1)
                .set(Select.field(AlgotradingRuntimeConfig.class, "maxMarginUtilizationPct"), null)
                .set(Select.field(AlgotradingRuntimeConfig.class, "maxMarginSharePct"), null)
                .set(Select.field(AlgotradingRuntimeConfig.class, "indicators"), List.of(stopIndicator()))
                .create();
        AlgotradingRuntimeConfig threeX = new AlgotradingRuntimeConfig(
                oneX.algotradingId(), oneX.brokerClientId(), oneX.instrumentPairId(), oneX.symbol(),
                oneX.timeframeCode(), oneX.directionMode(), oneX.exitMode(), oneX.sizingMode(),
                oneX.orderVolume(), oneX.tickSize(), oneX.stepSize(), oneX.minOrderQty(),
                oneX.maxOrderQty(), oneX.minNotionalValue(), 3, oneX.indicators(), null, null, null);

        assertThatThrownBy(() -> sizer.calculateQuantity(oneX, series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());
        assertThatThrownBy(() -> sizer.calculateQuantity(threeX, series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());
    }

    @Test
    void fixedVolumeSkipsSnapshotWithoutLimitsAndValidatesWhenLimitsAreSet() {
        AlgotradingRuntimeConfig noLimits = config(
                SizingMode.FIXED_VOLUME, new BigDecimal("5"), new BigDecimal("1"), List.of());
        assertThat(sizer.calculateQuantity(noLimits, series, PositionSide.LONG, new BigDecimal("100")))
                .isEqualByComparingTo("5");
        verify(broker, never()).getAccountMarginSnapshot(12L, 24L);

        when(broker.getAccountMarginSnapshot(12L, 24L))
                .thenReturn(new AccountMarginSnapshot(new BigDecimal("1000"), new BigDecimal("1000"), BigDecimal.ZERO));
        AlgotradingRuntimeConfig withShareLimit = Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "brokerClientId"), 12L)
                .set(Select.field(AlgotradingRuntimeConfig.class, "instrumentPairId"), 24L)
                .set(Select.field(AlgotradingRuntimeConfig.class, "sizingMode"), SizingMode.FIXED_VOLUME)
                .set(Select.field(AlgotradingRuntimeConfig.class, "orderVolume"), new BigDecimal("5"))
                .set(Select.field(AlgotradingRuntimeConfig.class, "stepSize"), new BigDecimal("1"))
                .set(Select.field(AlgotradingRuntimeConfig.class, "minOrderQty"), null)
                .set(Select.field(AlgotradingRuntimeConfig.class, "maxOrderQty"), null)
                .set(Select.field(AlgotradingRuntimeConfig.class, "minNotionalValue"), null)
                .set(Select.field(AlgotradingRuntimeConfig.class, "leverage"), 1)
                .set(Select.field(AlgotradingRuntimeConfig.class, "maxMarginUtilizationPct"), null)
                .set(Select.field(AlgotradingRuntimeConfig.class, "maxMarginSharePct"), new BigDecimal("40.00"))
                .set(Select.field(AlgotradingRuntimeConfig.class, "indicators"), List.of())
                .create();

        assertThatThrownBy(() -> sizer.calculateQuantity(withShareLimit, series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessageContaining("exceeds bot share cap=")
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());
    }

    @Test
    void riskPercentChecksAccountUtilizationAndBotShareAgainstTotalMarginBalance() {
        when(broker.getAccountMarginSnapshot(12L, 24L))
                .thenReturn(new AccountMarginSnapshot(new BigDecimal("1000"), new BigDecimal("800"), new BigDecimal("200")));
        when(trailingStop.calculateStopLoss(series, PositionSide.LONG, Map.of()))
                .thenReturn(Optional.of(new BigDecimal("95")));

        AlgotradingRuntimeConfig config = new AlgotradingRuntimeConfig(
                6L, 12L, 24L, SYMBOL, TimeframeCode.M1, DirectionMode.BOTH, ExitMode.SIGNAL_MARKET,
                SizingMode.RISK_PERCENT, new BigDecimal("2"), new BigDecimal("0.01"), new BigDecimal("0.25"),
                null, null, null, 1, List.of(stopIndicator()), null,
                new BigDecimal("50.00"), new BigDecimal("100.00"));

        assertThatThrownBy(() -> sizer.calculateQuantity(config, series, PositionSide.LONG, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessageContaining("exceeds account cap=")
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());

        AlgotradingRuntimeConfig threeX = new AlgotradingRuntimeConfig(
                6L, 12L, 24L, SYMBOL, TimeframeCode.M1, DirectionMode.BOTH, ExitMode.SIGNAL_MARKET,
                SizingMode.RISK_PERCENT, new BigDecimal("2"), new BigDecimal("0.01"), new BigDecimal("0.25"),
                null, null, null, 3, List.of(stopIndicator()), null,
                new BigDecimal("50.00"), new BigDecimal("20.00"));

        assertThat(sizer.calculateQuantity(threeX, series, PositionSide.LONG, new BigDecimal("100")))
                .isEqualByComparingTo("4");
    }

    private static StrategyIndicatorConfig stopIndicator() {
        return Instancio.of(StrategyIndicatorConfig.class)
                .set(Select.field(StrategyIndicatorConfig.class, "indicatorCode"), IndicatorCode.SAR)
                .set(Select.field(StrategyIndicatorConfig.class, "alias"), INDICATOR_ALIAS)
                .set(Select.field(StrategyIndicatorConfig.class, "role"), IndicatorRole.TRAILING_STOP)
                .set(Select.field(StrategyIndicatorConfig.class, "conditionGroup"), 1)
                .set(Select.field(StrategyIndicatorConfig.class, PARAMS_FIELD), Map.of())
                .create();
    }

    private static AlgotradingRuntimeConfig config(SizingMode sizingMode, BigDecimal orderVolume,
                                                   BigDecimal stepSize,
                                                   List<StrategyIndicatorConfig> indicators) {
        return config(sizingMode, orderVolume, stepSize, indicators, null, null, null);
    }

    private static AlgotradingRuntimeConfig config(SizingMode sizingMode, BigDecimal orderVolume,
                                                   BigDecimal stepSize,
                                                   List<StrategyIndicatorConfig> indicators,
                                                   BigDecimal minOrderQty, BigDecimal maxOrderQty,
                                                   BigDecimal minNotionalValue) {
        return Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "algotradingId"), 6L)
                .set(Select.field(AlgotradingRuntimeConfig.class, "brokerClientId"), 12L)
                .set(Select.field(AlgotradingRuntimeConfig.class, "instrumentPairId"), 24L)
                .set(Select.field(AlgotradingRuntimeConfig.class, "symbol"), SYMBOL)
                .set(Select.field(AlgotradingRuntimeConfig.class, "timeframeCode"), TimeframeCode.M1)
                .set(Select.field(AlgotradingRuntimeConfig.class, "directionMode"), DirectionMode.BOTH)
                .set(Select.field(AlgotradingRuntimeConfig.class, "exitMode"), ExitMode.SIGNAL_MARKET)
                .set(Select.field(AlgotradingRuntimeConfig.class, "sizingMode"), sizingMode)
                .set(Select.field(AlgotradingRuntimeConfig.class, "orderVolume"), orderVolume)
                .set(Select.field(AlgotradingRuntimeConfig.class, "tickSize"), new BigDecimal("0.01"))
                .set(Select.field(AlgotradingRuntimeConfig.class, "stepSize"), stepSize)
                .set(Select.field(AlgotradingRuntimeConfig.class, "minOrderQty"), minOrderQty)
                .set(Select.field(AlgotradingRuntimeConfig.class, "maxOrderQty"), maxOrderQty)
                .set(Select.field(AlgotradingRuntimeConfig.class, "minNotionalValue"), minNotionalValue)
                .set(Select.field(AlgotradingRuntimeConfig.class, "leverage"), 1)
                .set(Select.field(AlgotradingRuntimeConfig.class, "maxMarginUtilizationPct"), null)
                .set(Select.field(AlgotradingRuntimeConfig.class, "maxMarginSharePct"), null)
                .set(Select.field(AlgotradingRuntimeConfig.class, "indicators"), indicators)
                .create();
    }
}
