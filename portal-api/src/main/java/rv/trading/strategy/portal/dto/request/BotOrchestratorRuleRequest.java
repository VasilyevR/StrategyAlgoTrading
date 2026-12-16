package rv.trading.strategy.portal.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record BotOrchestratorRuleRequest(
        @NotNull Long algotradingId,
        boolean enabled,
        List<Long> timeframeIds,
        List<@Valid BotOrchestratorConditionRequest> conditions
) {
}
