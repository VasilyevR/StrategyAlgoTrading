package rv.trading.strategy.portal.dto.backtest;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

public record BotBacktestForm(
        @NotNull
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate fromDate,
        @NotNull
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate toDate,
        @NotNull
        @Positive
        BigDecimal initialBalance,
        @NotNull
        @DecimalMin("0")
        BigDecimal feeRatePercent,
        @NotNull
        @DecimalMin("0")
        BigDecimal slippagePercent
) {
}
