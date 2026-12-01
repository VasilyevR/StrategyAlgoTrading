package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import rv.trading.strategy.contracts.enums.TimeframeCode;

public record TimeframeRequest(@NotNull TimeframeCode code, @Positive int durationSeconds) {
}
