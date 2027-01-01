package rv.trading.strategy.engine.core.port.execution;

import java.math.BigDecimal;

public record AccountMarginSnapshot(
        BigDecimal totalMarginBalance,
        BigDecimal availableBalance,
        BigDecimal totalInitialMargin
) {
}
