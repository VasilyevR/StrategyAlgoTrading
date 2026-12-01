package rv.trading.strategy.contracts.dto.internal;

import jakarta.validation.constraints.NotNull;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;

public record WorkerStatusUpdateRequest(@NotNull AlgotradingStatus status, String errorMessage) {
}
