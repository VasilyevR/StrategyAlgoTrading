package rv.trading.strategy.engine.core.backtest;

import org.springframework.stereotype.Component;
import rv.trading.strategy.contracts.dto.internal.BacktestOrchestratorSwitchView;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.contracts.dto.internal.BacktestTimeframeSummary;
import rv.trading.strategy.contracts.dto.internal.BacktestTradeView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class BacktestMetricsCalculator {

    public BacktestReport buildReport(
            BacktestRequest request,
            BrokerCode brokerCode,
            String symbol,
            BacktestOrderLedger ledger,
            List<BacktestOrchestratorSwitchView> switches,
            boolean cached
    ) {
        List<BacktestTradeView> trades = ledger.getClosedTrades();
        BigDecimal initialBalance = ledger.getInitialBalance();
        BigDecimal finalBalance = ledger.getBalance().setScale(BacktestConstants.PRICE_SCALE, RoundingMode.HALF_UP);
        BigDecimal netPnl = finalBalance.subtract(initialBalance).setScale(BacktestConstants.PRICE_SCALE, RoundingMode.HALF_UP);
        BigDecimal returnPercent = percent(netPnl, initialBalance);

        BigDecimal totalCommission = BigDecimal.ZERO;
        BigDecimal totalGrossPnl = BigDecimal.ZERO;
        BigDecimal grossWins = BigDecimal.ZERO;
        BigDecimal grossLosses = BigDecimal.ZERO;
        int winningTrades = 0;
        int losingTrades = 0;

        for (BacktestTradeView trade : trades) {
            totalCommission = totalCommission.add(nonNullOrZero(trade.commission()));
            totalGrossPnl = totalGrossPnl.add(nonNullOrZero(trade.grossPnl()));
            BigDecimal tradeNet = nonNullOrZero(trade.netPnl());
            if (tradeNet.signum() > 0) {
                winningTrades++;
                grossWins = grossWins.add(tradeNet);
            } else {
                losingTrades++;
                grossLosses = grossLosses.add(tradeNet.abs());
            }
        }

        int totalTrades = trades.size();
        BigDecimal winRatePercent = totalTrades > 0
                ? BigDecimal.valueOf(winningTrades)
                        .multiply(BacktestConstants.HUNDRED)
                        .divide(BigDecimal.valueOf(totalTrades), BacktestConstants.PERCENT_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal profitFactor = computeProfitFactor(grossWins, grossLosses);
        BigDecimal feeShareOfGrossPercent = totalGrossPnl.signum() > 0
                ? percent(totalCommission, totalGrossPnl)
                : BigDecimal.ZERO;
        BigDecimal maxDrawdownPercent = computeMaxDrawdownPercent(ledger.getEquityCurve());
        List<BacktestTimeframeSummary> timeframeSummaries = buildTimeframeSummaries(trades);

        return new BacktestReport(
                request.algotradingId(),
                brokerCode,
                symbol,
                request.from(),
                request.to(),
                initialBalance.setScale(BacktestConstants.PRICE_SCALE, RoundingMode.HALF_UP),
                finalBalance,
                netPnl,
                returnPercent,
                totalCommission.setScale(BacktestConstants.PRICE_SCALE, RoundingMode.HALF_UP),
                feeShareOfGrossPercent,
                totalTrades,
                winningTrades,
                losingTrades,
                winRatePercent,
                profitFactor,
                maxDrawdownPercent,
                switches.size(),
                timeframeSummaries,
                switches,
                trades,
                cached
        );
    }

    private static BigDecimal computeProfitFactor(BigDecimal grossWins, BigDecimal grossLosses) {
        if (grossLosses.signum() == 0) {
            return grossWins.signum() > 0 ? null : BigDecimal.ZERO;
        }
        return grossWins.divide(grossLosses, BacktestConstants.PERCENT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal computeMaxDrawdownPercent(List<BigDecimal> equityCurve) {
        if (equityCurve == null || equityCurve.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal peak = equityCurve.get(0);
        BigDecimal maxDrawdown = BigDecimal.ZERO;
        for (BigDecimal equity : equityCurve) {
            if (equity.compareTo(peak) > 0) {
                peak = equity;
            }
            if (peak.signum() > 0) {
                BigDecimal drawdown = peak.subtract(equity)
                        .multiply(BacktestConstants.HUNDRED)
                        .divide(peak, BacktestConstants.PERCENT_SCALE, RoundingMode.HALF_UP);
                if (drawdown.compareTo(maxDrawdown) > 0) {
                    maxDrawdown = drawdown;
                }
            }
        }
        return maxDrawdown;
    }

    private static List<BacktestTimeframeSummary> buildTimeframeSummaries(List<BacktestTradeView> trades) {
        Map<TimeframeCode, List<BacktestTradeView>> byTimeframe = new EnumMap<>(TimeframeCode.class);
        for (BacktestTradeView trade : trades) {
            if (trade.timeframeCode() == null) {
                continue;
            }
            byTimeframe.computeIfAbsent(trade.timeframeCode(), ignored -> new ArrayList<>()).add(trade);
        }

        List<BacktestTimeframeSummary> summaries = new ArrayList<>();
        for (Map.Entry<TimeframeCode, List<BacktestTradeView>> entry : byTimeframe.entrySet()) {
            List<BacktestTradeView> group = entry.getValue();
            int count = group.size();
            int wins = 0;
            BigDecimal netPnl = BigDecimal.ZERO;
            BigDecimal commission = BigDecimal.ZERO;
            for (BacktestTradeView trade : group) {
                BigDecimal tradeNet = nonNullOrZero(trade.netPnl());
                if (tradeNet.signum() > 0) {
                    wins++;
                }
                netPnl = netPnl.add(tradeNet);
                commission = commission.add(nonNullOrZero(trade.commission()));
            }
            BigDecimal winRate = count > 0
                    ? BigDecimal.valueOf(wins)
                            .multiply(BacktestConstants.HUNDRED)
                            .divide(BigDecimal.valueOf(count), BacktestConstants.PERCENT_SCALE, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            summaries.add(new BacktestTimeframeSummary(
                    entry.getKey(),
                    count,
                    wins,
                    winRate,
                    netPnl.setScale(BacktestConstants.PRICE_SCALE, RoundingMode.HALF_UP),
                    commission.setScale(BacktestConstants.PRICE_SCALE, RoundingMode.HALF_UP)
            ));
        }
        summaries.sort(Comparator.comparing(summary -> summary.timeframeCode().duration()));
        return summaries;
    }

    private static BigDecimal percent(BigDecimal numerator, BigDecimal denominator) {
        if (denominator == null || denominator.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return numerator.multiply(BacktestConstants.HUNDRED)
                .divide(denominator, BacktestConstants.PERCENT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nonNullOrZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
