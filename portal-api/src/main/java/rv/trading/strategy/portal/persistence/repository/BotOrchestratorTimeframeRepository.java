package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorTimeframeEntity;

import java.util.Collection;
import java.util.List;

public interface BotOrchestratorTimeframeRepository extends JpaRepository<BotOrchestratorTimeframeEntity, Long> {

    List<BotOrchestratorTimeframeEntity> findByRuleId(Long ruleId);

    List<BotOrchestratorTimeframeEntity> findByRuleIdIn(Collection<Long> ruleIds);

    void deleteByRuleId(Long ruleId);
}
