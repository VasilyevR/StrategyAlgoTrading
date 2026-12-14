package rv.trading.strategy.contracts.dto.internal;

public record BotExecutionSummaryView(
        long algotradingId,
        boolean hasHistory,
        boolean hasOpenPosition,
        boolean hasActiveOrders
) {
}
