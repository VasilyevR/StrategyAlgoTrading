package rv.trading.strategy.contracts.dto.internal;

import rv.trading.strategy.contracts.enums.BrokerCode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record BacktestReport(
        long algotradingId,
        BrokerCode brokerCode,
        String symbol,
        Instant from,
        Instant to,
        BigDecimal initialBalance,
        BigDecimal finalBalance,
        BigDecimal netPnl,
        BigDecimal returnPercent,
        BigDecimal totalCommission,
        BigDecimal feeShareOfGrossPercent,
        int totalTrades,
        int winningTrades,
        int losingTrades,
        BigDecimal winRatePercent,
        BigDecimal profitFactor,
        BigDecimal maxDrawdownPercent,
        int orchestratorSwitchCount,
        List<BacktestTimeframeSummary> timeframeSummaries,
        List<BacktestOrchestratorSwitchView> orchestratorSwitches,
        List<BacktestTradeView> trades,
        boolean cached
) {
}
