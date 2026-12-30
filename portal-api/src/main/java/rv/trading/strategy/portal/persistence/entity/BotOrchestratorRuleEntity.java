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
@Table(name = "bot_orchestrator_rule")
@Getter
@Setter
@NoArgsConstructor
public class BotOrchestratorRuleEntity extends BaseEntity {

    @Column(name = "algotrading_id", nullable = false, unique = true)
    private Long algotradingId;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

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
