package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import rv.trading.strategy.contracts.enums.SizingMode;

import java.math.BigDecimal;

public record AlgotradingParametersRequest(
        @NotNull @Positive BigDecimal orderVolume,
        @Min(1) Integer leverage,
        SizingMode sizingMode,
        @Positive Long timeframeId
) {
}
