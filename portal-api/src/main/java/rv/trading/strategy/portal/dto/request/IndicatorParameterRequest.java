package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import rv.trading.strategy.contracts.enums.IndicatorParameterDataType;

public record IndicatorParameterRequest(@Positive long indicatorId,
                                        @NotNull @Size(max = 64) String paramKey,
                                        @NotNull IndicatorParameterDataType dataType,
                                        @NotNull @Size(max = 64) String defaultValue,
                                        String allowedValues,
                                        @Size(max = 255) String description) {
}
