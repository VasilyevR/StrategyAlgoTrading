package rv.trading.strategy.engine.core.port.runtime;

import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.engine.config.TradingEngineProperties;

import java.util.List;
import java.util.Optional;

final class ConfiguredRuntimeConfigAdapter implements RuntimeConfigPort {

    private final TradingEngineProperties properties;

    private final PortalWorkerStatusReporter statusReporter;

    ConfiguredRuntimeConfigAdapter(TradingEngineProperties properties,
                                   PortalWorkerStatusReporter statusReporter) {
        this.properties = properties;
        this.statusReporter = statusReporter;
    }

    @Override
    public List<AlgotradingRuntimeConfig> loadActiveConfigs() {
        return List.copyOf(properties.getAlgotradings());
    }

    @Override
    public Optional<AlgotradingRuntimeConfig> loadConfig(long algotradingId) {
        return properties.getAlgotradings().stream()
                .filter(config -> config.algotradingId() == algotradingId)
                .findFirst();
    }

    @Override
    public void reportWorkerStatus(long algotradingId, AlgotradingStatus status, String errorMessage) {
        statusReporter.report(algotradingId, status, errorMessage);
    }
}
