package rv.trading.strategy.contracts.dto.internal;

import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.TimeframeCode;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record OrchestratorRuntimeConfig(
        boolean enabled,
        @NotNull OrchestratorMode mode,
        TimeframeCode observerTimeframe,
        @NotNull List<TimeframeCode> timeframes,
        @NotNull @Valid List<OrchestratorConditionConfig> conditions
) {
}
