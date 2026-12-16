package rv.trading.strategy.engine.core.port.runtime;

import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.TimeframeCode;

import java.util.List;
import java.util.Optional;

public interface RuntimeConfigPort {
    List<AlgotradingRuntimeConfig> loadActiveConfigs();

    Optional<AlgotradingRuntimeConfig> loadConfig(long algotradingId);

    void reportWorkerStatus(long algotradingId, AlgotradingStatus status, String errorMessage);

    default void reportWorkerTimeframe(long algotradingId, TimeframeCode timeframeCode) {
    }
}
