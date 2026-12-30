package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.TimeframeCode;

import java.util.List;

public record BotOrchestratorTemplateView(
        long id,
        Long ownerId,
        String name,
        String description,
        OrchestratorMode mode,
        Long observerTimeframeId,
        TimeframeCode observerTimeframeCode,
        boolean publicTemplate,
        boolean editable,
        List<BotOrchestratorConditionView> conditions
) {
}
