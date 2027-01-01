package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.SizingMode;

import java.math.BigDecimal;

public record AlgotradingRequest(@Positive long brokerClientId, @Positive long strategyId,
                                 @Positive long instrumentPairId, @Positive long timeframeId,
                                 @NotNull DirectionMode directionMode, @NotNull SizingMode sizingMode,
                                 @NotNull @Positive BigDecimal orderVolume,
                                 @Min(1) Integer leverage,
                                 @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") BigDecimal maxMarginSharePct) {

    public AlgotradingRequest(
            long brokerClientId,
            long strategyId,
            long instrumentPairId,
            long timeframeId,
            DirectionMode directionMode,
            SizingMode sizingMode,
            BigDecimal orderVolume,
            Integer leverage
    ) {
        this(brokerClientId, strategyId, instrumentPairId, timeframeId, directionMode, sizingMode, orderVolume, leverage, null);
    }
}
