package rv.trading.strategy.contracts.dto.internal;

import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.TimeframeCode;

import java.math.BigDecimal;
import java.time.Instant;

public record BacktestTradeView(
        PositionSide side,
        TimeframeCode timeframeCode,
        BigDecimal quantity,
        BigDecimal entryPrice,
        BigDecimal exitPrice,
        BigDecimal grossPnl,
        BigDecimal commission,
        BigDecimal netPnl,
        BigDecimal returnPercent,
        String exitReason,
        Instant openedAt,
        Instant closedAt
) {
}
