package rv.trading.strategy.portal.dto.backtest;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import rv.trading.strategy.contracts.enums.BacktestTickMode;

import java.math.BigDecimal;

public record BotBacktestForm(
        @Min(1)
        @Max(180)
        int periodDays,
        @NotNull
        @Positive
        BigDecimal initialBalance,
        @NotNull
        @DecimalMin("0")
        BigDecimal feeRatePercent,
        @NotNull
        @DecimalMin("0")
        BigDecimal slippagePercent,
        @NotNull
        BacktestTickMode tickMode
) {
}
