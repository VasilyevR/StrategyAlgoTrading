package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.ExitMode;

public record StrategyExitModeUpdateContext(
        long strategyId,
        ExitMode requestedExitMode,
        boolean hasTrailingStopIndicator
) {
}
