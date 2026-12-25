package rv.trading.strategy.portal.dto.view;

import java.util.List;

public record BotOrchestratorTemplateView(
        long id,
        String name,
        List<BotOrchestratorConditionView> conditions
) {
}
