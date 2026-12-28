package rv.trading.strategy.portal.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import rv.trading.strategy.portal.PortalApiApplication;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorRuleTemplateEntity;
import rv.trading.strategy.portal.persistence.repository.BotOrchestratorRuleTemplateRepository;

import jakarta.persistence.EntityManager;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = PortalApiApplication.class, properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "spring.flyway.locations=classpath:db/migration",
        "portal.bootstrap-admin.login=",
        "portal.bootstrap-admin.password=",
        "security.crypto.master-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
class PortalPersistenceValidationTest {
    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private BotOrchestratorRuleTemplateRepository templateRepository;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void mapsOnlyPortalOwnedTablesAgainstFlywaySchema() {
        assertThat(entityManager.getMetamodel().getEntities())
                .extracting(entity -> entity.getJavaType().getSimpleName())
                .containsExactlyInAnyOrder(
                        "UserEntity",
                        "BrokerEntity",
                        "BrokerClientEntity",
                        "InstrumentEntity",
                        "InstrumentPairEntity",
                        "TimeframeEntity",
                        "IndicatorEntity",
                        "IndicatorParameterEntity",
                        "StrategyEntity",
                        "StrategyIndicatorEntity",
                        "StrategyShareEntity",
                        "AlgotradingEntity",
                        "BotOrchestratorRuleEntity",
                        "BotOrchestratorTimeframeEntity",
                        "BotOrchestratorConditionEntity",
                        "BotOrchestratorRuleTemplateEntity",
                        "BotOrchestratorTemplateConditionEntity"
                )
                .doesNotContain("CandleEntity", "OrderEntity", "PositionEntity", "SignalEntity");
    }

    @Test
    void flywayDoesNotSeedAnAdministratorWhenBootstrapCredentialsAreUnset() {
        Long userCount = entityManager.createQuery("select count(u) from UserEntity u", Long.class)
                .getSingleResult();

        assertThat(userCount).isZero();
    }

    @Test
    void publicTemplateNameQueriesAreCaseInsensitiveAndExcludeCurrentTemplate() {
        Instant now = Instant.now();
        BotOrchestratorRuleTemplateEntity template = new BotOrchestratorRuleTemplateEntity();
        template.setUserId(null);
        template.setName("Orchestrator Public Uniqueness");
        template.setCreatedAt(now);
        template.setUpdatedAt(now);
        BotOrchestratorRuleTemplateEntity savedTemplate = templateRepository.saveAndFlush(template);

        assertThat(templateRepository.existsPublicTemplateByNameIgnoreCase("orchestrator public uniqueness"))
                .isTrue();
        assertThat(templateRepository.existsOtherPublicTemplateByNameIgnoreCase(
                "ORCHESTRATOR PUBLIC UNIQUENESS", savedTemplate.getId())).isFalse();
        assertThat(templateRepository.existsOtherPublicTemplateByNameIgnoreCase(
                "orchestrator public uniqueness", Long.MAX_VALUE)).isTrue();
    }
}
