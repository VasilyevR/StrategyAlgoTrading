package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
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

    @Query("select case when count(template) > 0 then true else false end "
            + "from BotOrchestratorRuleTemplateEntity template "
            + "where template.userId is null and lower(template.name) = lower(:name)")
    boolean existsPublicTemplateByNameIgnoreCase(@Param("name") String name);

    @Query("select case when count(template) > 0 then true else false end "
            + "from BotOrchestratorRuleTemplateEntity template "
            + "where template.userId is null and lower(template.name) = lower(:name) and template.id <> :id")
    boolean existsOtherPublicTemplateByNameIgnoreCase(@Param("name") String name, @Param("id") Long id);
}
