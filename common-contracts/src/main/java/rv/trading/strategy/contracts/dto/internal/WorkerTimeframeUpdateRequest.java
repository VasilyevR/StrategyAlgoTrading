package rv.trading.strategy.contracts.dto.internal;

import jakarta.validation.constraints.NotNull;
import rv.trading.strategy.contracts.enums.TimeframeCode;

public record WorkerTimeframeUpdateRequest(@NotNull TimeframeCode timeframeCode) {
}
