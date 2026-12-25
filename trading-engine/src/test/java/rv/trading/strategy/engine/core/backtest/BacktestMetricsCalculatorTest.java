package rv.trading.strategy.engine.core.backtest;

import org.junit.jupiter.api.Test;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.contracts.enums.BacktestTickMode;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;
import org.instancio.Instancio;
import org.instancio.Select;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BacktestMetricsCalculatorTest {

    private final BacktestMetricsCalculator calculator = new BacktestMetricsCalculator();

    @Test
    void returnsNullProfitFactorWhenOnlyWinningTradesAndUsesSignedGrossForFeeShare() {
        Instant t0 = Instant.parse("2026-01-01T00:00:00Z");
        BacktestClock clock = new BacktestClock(t0);
        AlgotradingRuntimeConfig config = Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "timeframeCode"), TimeframeCode.H1)
                .create();
        BacktestRuntimeConfigPort runtimeConfigPort = new BacktestRuntimeConfigPort(config, clock);
        BacktestOrderLedger ledger = new BacktestOrderLedger(new BigDecimal("1000"), clock, runtimeConfigPort);

        PositionEntity winH1 = closedPosition(PositionSide.LONG, new BigDecimal("100"), BigDecimal.ONE,
                new BigDecimal("90"), new BigDecimal("10"));
        ledger.savePosition(winH1);

        BacktestRequest request = new BacktestRequest(
                1L, t0, t0.plusSeconds(3600), new BigDecimal("1000"),
                new BigDecimal("0.1"), BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS);

        BacktestReport report = calculator.buildReport(request, BrokerCode.BYBIT, "BTCUSDT", ledger, List.of(), false);

        assertThat(report.profitFactor()).isNull();
        assertThat(report.feeShareOfGrossPercent()).isEqualByComparingTo(new BigDecimal("10.0000"));
        assertThat(report.winningTrades()).isEqualTo(1);
        assertThat(report.losingTrades()).isZero();
        assertThat(report.winningTrades() + report.losingTrades()).isEqualTo(report.totalTrades());
    }

    @Test
    void countsBreakEvenTradeAsLosingReturnsZeroFeeShareWhenGrossNegativeAndSortsTimeframes() {
        Instant t0 = Instant.parse("2026-01-01T00:00:00Z");
        BacktestClock clock = new BacktestClock(t0);
        AlgotradingRuntimeConfig config = Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "timeframeCode"), TimeframeCode.H1)
                .create();
        BacktestRuntimeConfigPort runtimeConfigPort = new BacktestRuntimeConfigPort(config, clock);
        BacktestOrderLedger ledger = new BacktestOrderLedger(new BigDecimal("1000"), clock, runtimeConfigPort);

        runtimeConfigPort.reportWorkerTimeframe(1L, TimeframeCode.H1);
        ledger.savePosition(closedPosition(PositionSide.LONG, new BigDecimal("100"), BigDecimal.ONE,
                new BigDecimal("-50"), new BigDecimal("5")));

        runtimeConfigPort.reportWorkerTimeframe(1L, TimeframeCode.M15);
        ledger.savePosition(closedPosition(PositionSide.LONG, new BigDecimal("100"), BigDecimal.ONE,
                BigDecimal.ZERO, BigDecimal.ZERO));

        BacktestRequest request = new BacktestRequest(
                1L, t0, t0.plusSeconds(3600), new BigDecimal("1000"),
                new BigDecimal("0.1"), BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS);

        BacktestReport report = calculator.buildReport(request, BrokerCode.BYBIT, "BTCUSDT", ledger, List.of(), false);

        assertThat(report.totalTrades()).isEqualTo(2);
        assertThat(report.winningTrades()).isZero();
        assertThat(report.losingTrades()).isEqualTo(2);
        assertThat(report.feeShareOfGrossPercent()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(report.profitFactor()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(report.timeframeSummaries())
                .extracting(summary -> summary.timeframeCode())
                .containsExactly(TimeframeCode.M15, TimeframeCode.H1);
    }

    private static PositionEntity closedPosition(
            PositionSide side,
            BigDecimal entryPrice,
            BigDecimal quantity,
            BigDecimal netPnl,
            BigDecimal commission
    ) {
        PositionEntity position = new PositionEntity();
        position.setBrokerClientId(1L);
        position.setInstrumentPairId(1L);
        position.setAlgotradingId(1L);
        position.setSide(side);
        position.setAvgEntryPrice(entryPrice);
        position.setQuantity(quantity);
        position.setStatus(PositionStatus.CLOSED);
        position.setRealizedPnl(netPnl);
        position.setTotalCommission(commission);
        return position;
    }
}
