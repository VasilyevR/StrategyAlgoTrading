package rv.trading.strategy.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "bot_orchestrator_timeframe")
@Getter
@Setter
@NoArgsConstructor
public class BotOrchestratorTimeframeEntity extends BaseEntity {

    @Column(name = "rule_id", nullable = false)
    private Long ruleId;

    @Column(name = "timeframe_id", nullable = false)
    private Long timeframeId;
}
