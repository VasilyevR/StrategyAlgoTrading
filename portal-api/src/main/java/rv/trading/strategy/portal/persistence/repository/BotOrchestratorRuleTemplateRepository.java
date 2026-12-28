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

    List<BotOrchestratorRuleTemplateEntity> findByUserIdOrUserIdIsNullOrderByNameAscIdAsc(Long userId);

    Optional<BotOrchestratorRuleTemplateEntity> findByIdAndUserId(Long id, Long userId);

    Optional<BotOrchestratorRuleTemplateEntity> findByIdAndUserIdIsNull(Long id);

    boolean existsByUserIdAndName(Long userId, String name);

    boolean existsByUserIdAndNameAndIdNot(Long userId, String name, Long id);
}
