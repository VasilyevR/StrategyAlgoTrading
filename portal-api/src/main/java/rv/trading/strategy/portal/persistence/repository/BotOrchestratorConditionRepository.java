package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorConditionEntity;

import java.util.Collection;
import java.util.List;

public interface BotOrchestratorConditionRepository extends JpaRepository<BotOrchestratorConditionEntity, Long> {

    List<BotOrchestratorConditionEntity> findByRuleIdOrderByConditionGroupAscSortOrderAscIdAsc(Long ruleId);

    List<BotOrchestratorConditionEntity> findByRuleIdInOrderByConditionGroupAscSortOrderAscIdAsc(Collection<Long> ruleIds);

    void deleteByRuleId(Long ruleId);
}
