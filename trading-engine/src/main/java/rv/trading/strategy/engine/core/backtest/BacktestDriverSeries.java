package rv.trading.strategy.engine.core.backtest;

import rv.trading.strategy.contracts.event.CandleEvent;

import java.util.List;

public record BacktestDriverSeries(
        List<CandleEvent> candles,
        boolean minuteStreamActive
) {
}
