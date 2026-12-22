package rv.trading.strategy.contracts.dto.internal;

import java.math.BigDecimal;

public record BotKellyRiskView(
        long algotradingId,
        int closedTrades,
        int winningTrades,
        BigDecimal winRatePercent,
        BigDecimal payoffRatio,
        BigDecimal rawKellyPercent,
        BigDecimal recommendedRiskPercent,
        boolean hasPositions,
        boolean positiveExpectancy
) {
}
