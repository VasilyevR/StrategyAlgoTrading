package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.BotOrchestratorRuleEntity;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BotOrchestratorRuleRepository extends PortalRepository<BotOrchestratorRuleEntity, Long> {

    @Override
    default String resourceName() {
        return "Orchestrator rule";
    }

    Optional<BotOrchestratorRuleEntity> findByAlgotradingId(Long algotradingId);

    List<BotOrchestratorRuleEntity> findByAlgotradingIdIn(Collection<Long> algotradingIds);

    boolean existsByAlgotradingId(Long algotradingId);
}
