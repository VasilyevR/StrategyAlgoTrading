package rv.trading.strategy.portal.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import rv.trading.strategy.contracts.enums.OrchestratorMode;

import java.util.List;

public record BotOrchestratorRuleRequest(
        @NotNull Long algotradingId,
        boolean enabled,
        OrchestratorMode mode,
        Long observerTimeframeId,
        List<Long> timeframeIds,
        List<@Valid BotOrchestratorConditionRequest> conditions
) {
}
