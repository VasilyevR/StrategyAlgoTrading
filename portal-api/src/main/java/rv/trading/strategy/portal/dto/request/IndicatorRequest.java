package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import rv.trading.strategy.contracts.enums.IndicatorCode;

public record IndicatorRequest(@NotNull IndicatorCode code, @NotNull @Size(max = 100) String name,
                               String description) {
}
