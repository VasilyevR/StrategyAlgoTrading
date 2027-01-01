package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import rv.trading.strategy.contracts.enums.SizingMode;

import java.math.BigDecimal;

public record AlgotradingParametersRequest(
        @NotNull @Positive BigDecimal orderVolume,
        @Min(1) Integer leverage,
        SizingMode sizingMode,
        @Positive Long timeframeId,
        @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") BigDecimal maxMarginSharePct
) {

    public AlgotradingParametersRequest(
            BigDecimal orderVolume,
            Integer leverage,
            SizingMode sizingMode,
            Long timeframeId
    ) {
        this(orderVolume, leverage, sizingMode, timeframeId, null);
    }
}
