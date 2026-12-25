package rv.trading.strategy.portal.validation;

import rv.trading.strategy.portal.dto.request.BotOrchestratorTemplateRequest;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;

import java.util.Map;

public record OrchestratorTemplateContext(
        BotOrchestratorTemplateRequest request,
        boolean nameAlreadyExists,
        Map<Long, IndicatorEntity> indicatorsById
) {
}
