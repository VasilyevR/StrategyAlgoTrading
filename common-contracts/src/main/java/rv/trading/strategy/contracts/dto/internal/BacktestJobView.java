package rv.trading.strategy.contracts.dto.internal;

import rv.trading.strategy.contracts.enums.BacktestJobStatus;

import java.time.Instant;

public record BacktestJobView(
        String jobId,
        long algotradingId,
        BacktestJobStatus status,
        BacktestReport report,
        String errorMessage,
        Instant createdAt,
        Instant completedAt
) {
}
