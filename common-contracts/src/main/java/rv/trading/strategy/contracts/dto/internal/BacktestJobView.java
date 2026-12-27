package rv.trading.strategy.contracts.dto.internal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import rv.trading.strategy.contracts.enums.BacktestJobStatus;

import java.time.Instant;

public record BacktestJobView(
        String jobId,
        long algotradingId,
        BacktestJobStatus status,
        BacktestReport report,
        String errorMessage,
        Instant createdAt,
        Instant completedAt,
        @Min(0) @Max(100)
        int progressPercent,
        String progressStage
) {
}
