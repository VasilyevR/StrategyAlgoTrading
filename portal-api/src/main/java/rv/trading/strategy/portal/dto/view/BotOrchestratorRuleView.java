package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.TimeframeCode;

import java.time.Instant;
import java.util.List;

public record BotOrchestratorRuleView(
        Long id,
        Long algotradingId,
        String symbol,
        TimeframeCode activeTimeframeCode,
        boolean enabled,
        List<TimeframeCode> timeframes,
        List<Long> timeframeIds,
        List<BotOrchestratorConditionView> conditions,
        Instant createdAt,
        Instant updatedAt
) {
}
