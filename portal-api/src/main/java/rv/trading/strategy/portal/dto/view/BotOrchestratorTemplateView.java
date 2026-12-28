package rv.trading.strategy.portal.dto.view;

import java.util.List;

public record BotOrchestratorTemplateView(
        long id,
        Long ownerId,
        String name,
        String description,
        boolean publicTemplate,
        boolean editable,
        List<BotOrchestratorConditionView> conditions
) {
}
