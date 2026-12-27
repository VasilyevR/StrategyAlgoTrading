package rv.trading.strategy.engine.core.backtest;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class BacktestJobProgress {

    private final AtomicInteger progressPercent = new AtomicInteger(BacktestConstants.PROGRESS_PERCENT_START);

    private final AtomicReference<String> progressStage = new AtomicReference<>(
            BacktestConstants.PROGRESS_STAGE_STARTING);

    public void update(int percent, String stage) {
        progressPercent.set(percent);
        progressStage.set(stage);
    }

    public void complete() {
        update(BacktestConstants.PROGRESS_PERCENT_COMPLETE, BacktestConstants.PROGRESS_STAGE_COMPLETED);
    }

    public int progressPercent() {
        return progressPercent.get();
    }

    public String progressStage() {
        return progressStage.get();
    }
}
