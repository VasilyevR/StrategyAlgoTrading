package rv.trading.strategy.portal.validation;

import rv.trading.strategy.portal.dto.request.BotOrchestratorRuleRequest;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

import java.util.List;
import java.util.Map;

public record OrchestratorRuleContext(
        BotOrchestratorRuleRequest request,
        AlgotradingEntity bot,
        boolean creating,
        boolean ruleAlreadyExists,
        List<TimeframeEntity> resolvedTimeframes,
        Map<Long, IndicatorEntity> indicatorsById
) {
}
