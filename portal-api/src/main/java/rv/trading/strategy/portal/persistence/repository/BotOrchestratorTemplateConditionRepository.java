package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.BotOrchestratorTemplateConditionEntity;

import java.util.Collection;
import java.util.List;

public interface BotOrchestratorTemplateConditionRepository
        extends PortalRepository<BotOrchestratorTemplateConditionEntity, Long> {

    @Override
    default String resourceName() {
        return "Orchestrator template condition";
    }

    List<BotOrchestratorTemplateConditionEntity> findByTemplateIdOrderByConditionGroupAscSortOrderAscIdAsc(
            Long templateId);

    List<BotOrchestratorTemplateConditionEntity> findByTemplateIdInOrderByConditionGroupAscSortOrderAscIdAsc(
            Collection<Long> templateIds);

    void deleteByTemplateId(Long templateId);
}
