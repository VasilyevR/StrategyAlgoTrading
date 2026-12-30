package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.enums.OrchestratorMode;

import java.time.Instant;
import java.util.List;

public record BotOrchestratorRuleView(
        Long id,
        Long algotradingId,
        String symbol,
        TimeframeCode activeTimeframeCode,
        boolean enabled,
        OrchestratorMode mode,
        Long observerTimeframeId,
        TimeframeCode observerTimeframeCode,
        List<TimeframeCode> timeframes,
        List<Long> timeframeIds,
        List<BotOrchestratorConditionView> conditions,
        Instant createdAt,
        Instant updatedAt
) {
}
