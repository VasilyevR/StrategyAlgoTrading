package rv.trading.strategy.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import rv.trading.strategy.contracts.enums.OrchestratorMode;

import java.time.Instant;

@Entity
@Table(name = "bot_orchestrator_rule_template")
@Getter
@Setter
@NoArgsConstructor
public class BotOrchestratorRuleTemplateEntity extends BaseEntity {

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 32)
    private OrchestratorMode mode = OrchestratorMode.PRIORITY_STICKY;

    @Column(name = "observer_timeframe_id")
    private Long observerTimeframeId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
