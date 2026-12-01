package rv.trading.strategy.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "strategy_share")
@Getter
@Setter
@NoArgsConstructor
public class StrategyShareEntity extends BaseEntity {
    @Column(name = "strategy_id", nullable = false)
    private Long strategyId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "allow_copy", nullable = false)
    private boolean allowCopy;

    @Column(name = "granted_by", nullable = false)
    private Long grantedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
