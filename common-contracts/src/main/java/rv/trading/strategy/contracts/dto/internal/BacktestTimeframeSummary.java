package rv.trading.strategy.contracts.dto.internal;

import rv.trading.strategy.contracts.enums.TimeframeCode;

import java.math.BigDecimal;

public record BacktestTimeframeSummary(
        TimeframeCode timeframeCode,
        int trades,
        int winningTrades,
        BigDecimal winRatePercent,
        BigDecimal netPnl,
        BigDecimal totalCommission
) {
}
