package rv.trading.strategy.portal.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorRole;

import java.util.List;
import java.util.Map;

public record StrategyRequest(
        @NotBlank @Size(max = 128) String name,
        String description,
        @NotNull ExitMode exitMode,
        @NotNull @NotEmpty @Valid List<IndicatorRequest> indicators
) {
    public record IndicatorRequest(
            @Positive long indicatorId,
            @NotBlank @Size(max = 64) String alias,
            @NotNull IndicatorRole role,
            @Positive int conditionGroup,
            @NotNull Map<String, Object> params
    ) {
    }
}
