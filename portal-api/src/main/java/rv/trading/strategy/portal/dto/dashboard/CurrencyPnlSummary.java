package rv.trading.strategy.portal.dto.dashboard;

import java.math.BigDecimal;

public record CurrencyPnlSummary(
        String currency,
        long trades,
        BigDecimal netPnl,
        BigDecimal totalCommission
) {
    public CurrencyPnlSummary merge(CurrencyPnlSummary other) {
        return new CurrencyPnlSummary(
                currency,
                trades + other.trades,
                netPnl.add(other.netPnl),
                totalCommission.add(other.totalCommission)
        );
    }
}
