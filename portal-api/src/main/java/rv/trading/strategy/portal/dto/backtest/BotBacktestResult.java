package rv.trading.strategy.portal.dto.backtest;

import rv.trading.strategy.contracts.dto.internal.BacktestReport;

public record BotBacktestResult(
        BacktestReport report,
        String errorMessage
) {

    public boolean hasError() {
        return errorMessage != null && !errorMessage.isBlank();
    }
}
