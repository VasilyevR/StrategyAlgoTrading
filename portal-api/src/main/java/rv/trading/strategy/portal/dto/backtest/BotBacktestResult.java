package rv.trading.strategy.portal.dto.backtest;

import rv.trading.strategy.contracts.dto.internal.BacktestReport;

public record BotBacktestResult(
        BacktestReport report,
        String errorMessage,
        String pendingJobId,
        int progressPercent,
        String progressStage
) {

    public boolean hasError() {
        return errorMessage != null && !errorMessage.isBlank();
    }

    public boolean isRunning() {
        return pendingJobId != null && !pendingJobId.isBlank() && !hasError() && report == null;
    }
}
