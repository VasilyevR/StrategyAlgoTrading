package rv.trading.strategy.contracts.dto.internal;

import rv.trading.strategy.contracts.enums.TimeframeCode;

import java.time.Instant;

public record BacktestOrchestratorSwitchView(
        TimeframeCode fromTimeframe,
        TimeframeCode toTimeframe,
        Instant switchedAt
) {
}
