package rv.trading.strategy.engine.core.backtest;

@FunctionalInterface
public interface BacktestProgressListener {

    BacktestProgressListener NO_OP = (percent, stage) -> {
    };

    void onProgress(int percent, String stage);
}
