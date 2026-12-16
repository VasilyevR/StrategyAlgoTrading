package rv.trading.strategy.contracts.dto.internal;

import rv.trading.strategy.contracts.enums.TimeframeCode;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record OrchestratorRuntimeConfig(
        boolean enabled,
        @NotNull List<TimeframeCode> timeframes,
        @NotNull @Valid List<OrchestratorConditionConfig> conditions
) {
}
