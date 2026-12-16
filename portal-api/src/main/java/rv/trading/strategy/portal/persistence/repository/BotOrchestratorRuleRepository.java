package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorRuleEntity;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BotOrchestratorRuleRepository extends JpaRepository<BotOrchestratorRuleEntity, Long> {

    Optional<BotOrchestratorRuleEntity> findByAlgotradingId(Long algotradingId);

    List<BotOrchestratorRuleEntity> findByAlgotradingIdIn(Collection<Long> algotradingIds);

    boolean existsByAlgotradingId(Long algotradingId);
}
