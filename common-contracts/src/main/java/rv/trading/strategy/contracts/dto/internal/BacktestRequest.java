package rv.trading.strategy.contracts.dto.internal;

import rv.trading.strategy.contracts.enums.BacktestTickMode;

import java.math.BigDecimal;
import java.time.Instant;

public record BacktestRequest(
        long algotradingId,
        Instant from,
        Instant to,
        BigDecimal initialBalance,
        BigDecimal feeRatePercent,
        BigDecimal slippagePercent,
        BacktestTickMode tickMode
) {
}
