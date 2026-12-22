package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.BotOrchestratorTimeframeEntity;

import java.util.Collection;
import java.util.List;

public interface BotOrchestratorTimeframeRepository extends PortalRepository<BotOrchestratorTimeframeEntity, Long> {

    @Override
    default String resourceName() {
        return "Orchestrator timeframe";
    }

    List<BotOrchestratorTimeframeEntity> findByRuleId(Long ruleId);

    List<BotOrchestratorTimeframeEntity> findByRuleIdIn(Collection<Long> ruleIds);

    void deleteByRuleId(Long ruleId);
}
