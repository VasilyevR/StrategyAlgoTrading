package rv.trading.strategy.engine.core.backtest;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.BacktestOrchestratorSwitchView;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@RequiredArgsConstructor
public class BacktestRuntimeConfigPort implements RuntimeConfigPort {

    private final AlgotradingRuntimeConfig runtimeConfig;

    private final BacktestClock clock;

    private final List<BacktestOrchestratorSwitchView> switches = new ArrayList<>();

    private TimeframeCode activeTimeframe;

    @Getter
    private AlgotradingStatus lastStatus;

    @Getter
    private String lastErrorMessage;

    @Override
    public List<AlgotradingRuntimeConfig> loadActiveConfigs() {
        return List.of(runtimeConfig);
    }

    @Override
    public Optional<AlgotradingRuntimeConfig> loadConfig(long algotradingId) {
        if (runtimeConfig.algotradingId() == algotradingId) {
            return Optional.of(runtimeConfig);
        }
        return Optional.empty();
    }

    @Override
    public void reportWorkerStatus(long algotradingId, AlgotradingStatus status, String errorMessage) {
        this.lastStatus = status;
        this.lastErrorMessage = errorMessage;
    }

    @Override
    public void reportWorkerTimeframe(long algotradingId, TimeframeCode timeframeCode) {
        TimeframeCode from = this.activeTimeframe != null ? this.activeTimeframe : runtimeConfig.timeframeCode();
        this.activeTimeframe = timeframeCode;
        switches.add(new BacktestOrchestratorSwitchView(from, timeframeCode, clock.instant()));
    }

    public TimeframeCode getActiveTimeframe() {
        return activeTimeframe != null ? activeTimeframe : runtimeConfig.timeframeCode();
    }

    public List<BacktestOrchestratorSwitchView> getSwitches() {
        return List.copyOf(switches);
    }
}
