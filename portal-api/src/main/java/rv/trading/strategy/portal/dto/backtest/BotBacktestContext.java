package rv.trading.strategy.portal.dto.backtest;

import rv.trading.strategy.contracts.enums.TimeframeCode;

public record BotBacktestContext(
        long botId,
        String symbol,
        String strategyName,
        String brokerName,
        TimeframeCode timeframeCode,
        boolean orchestrated,
        BotBacktestForm defaultForm
) {
}
