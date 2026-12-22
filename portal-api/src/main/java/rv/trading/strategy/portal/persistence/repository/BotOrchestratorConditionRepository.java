package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.BotOrchestratorConditionEntity;

import java.util.Collection;
import java.util.List;

public interface BotOrchestratorConditionRepository extends PortalRepository<BotOrchestratorConditionEntity, Long> {

    @Override
    default String resourceName() {
        return "Orchestrator condition";
    }

    List<BotOrchestratorConditionEntity> findByRuleIdOrderByConditionGroupAscSortOrderAscIdAsc(Long ruleId);

    List<BotOrchestratorConditionEntity> findByRuleIdInOrderByConditionGroupAscSortOrderAscIdAsc(Collection<Long> ruleIds);

    void deleteByRuleId(Long ruleId);
}
