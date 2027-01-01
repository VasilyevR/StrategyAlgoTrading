package rv.trading.strategy.contracts.dto.internal;

import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.contracts.enums.TimeframeCode;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.List;

public record AlgotradingRuntimeConfig(
        @Positive
        long algotradingId,
        @Positive
        long brokerClientId,
        @Positive
        long instrumentPairId,
        @NotBlank String symbol,
        @NotNull TimeframeCode timeframeCode,
        @NotNull DirectionMode directionMode,
        @NotNull ExitMode exitMode,
        @NotNull SizingMode sizingMode,
        @NotNull @Positive BigDecimal orderVolume,
        @NotNull @Positive BigDecimal tickSize,
        @NotNull @Positive BigDecimal stepSize,
        BigDecimal minOrderQty,
        BigDecimal maxOrderQty,
        BigDecimal minNotionalValue,
        @Min(1) Integer leverage,
        @NotNull @Valid List<StrategyIndicatorConfig> indicators,
        @Valid OrchestratorRuntimeConfig orchestrator,
        @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") BigDecimal maxMarginUtilizationPct,
        @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") BigDecimal maxMarginSharePct
) {

    public AlgotradingRuntimeConfig(
            long algotradingId,
            long brokerClientId,
            long instrumentPairId,
            String symbol,
            TimeframeCode timeframeCode,
            DirectionMode directionMode,
            ExitMode exitMode,
            SizingMode sizingMode,
            BigDecimal orderVolume,
            BigDecimal tickSize,
            BigDecimal stepSize,
            BigDecimal minOrderQty,
            BigDecimal maxOrderQty,
            BigDecimal minNotionalValue,
            Integer leverage,
            List<StrategyIndicatorConfig> indicators,
            OrchestratorRuntimeConfig orchestrator
    ) {
        this(algotradingId, brokerClientId, instrumentPairId, symbol, timeframeCode,
                directionMode, exitMode, sizingMode, orderVolume, tickSize, stepSize,
                minOrderQty, maxOrderQty, minNotionalValue, leverage, indicators, orchestrator,
                null, null);
    }

    public int effectiveLeverage() {
        return leverage == null ? 1 : leverage;
    }

    public BigDecimal effectiveMaxMarginSharePct() {
        return maxMarginSharePct == null ? BigDecimal.valueOf(100) : maxMarginSharePct;
    }
}
