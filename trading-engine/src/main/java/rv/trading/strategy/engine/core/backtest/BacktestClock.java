package rv.trading.strategy.engine.core.backtest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

public class BacktestClock extends Clock {

    private final ZoneId zone;

    private Instant currentInstant;

    public BacktestClock(Instant initialInstant) {
        this(initialInstant, ZoneOffset.UTC);
    }

    public BacktestClock(Instant initialInstant, ZoneId zone) {
        this.currentInstant = initialInstant;
        this.zone = zone;
    }

    public void advanceTo(Instant instant) {
        if (instant != null) {
            this.currentInstant = instant;
        }
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId targetZone) {
        return new BacktestClock(currentInstant, targetZone);
    }

    @Override
    public Instant instant() {
        return currentInstant;
    }
}
