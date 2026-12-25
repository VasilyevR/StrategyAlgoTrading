package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.BotOrchestratorRuleTemplateEntity;

import java.util.List;
import java.util.Optional;

public interface BotOrchestratorRuleTemplateRepository extends PortalRepository<BotOrchestratorRuleTemplateEntity, Long> {

    @Override
    default String resourceName() {
        return "Orchestrator rule template";
    }

    List<BotOrchestratorRuleTemplateEntity> findByUserIdOrderByNameAscIdAsc(Long userId);

    Optional<BotOrchestratorRuleTemplateEntity> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserIdAndName(Long userId, String name);

    boolean existsByUserIdAndNameAndIdNot(Long userId, String name, Long id);
}
