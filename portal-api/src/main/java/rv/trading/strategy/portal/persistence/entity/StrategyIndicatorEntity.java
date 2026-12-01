package rv.trading.strategy.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import rv.trading.strategy.contracts.enums.IndicatorRole;

import java.util.Map;

@Entity
@Table(name = "strategy_indicator")
@Getter
@Setter
@NoArgsConstructor
public class StrategyIndicatorEntity extends BaseEntity {
    @Column(name = "strategy_id", nullable = false)
    private Long strategyId;

    @Column(name = "indicator_id", nullable = false)
    private Long indicatorId;

    @Column(name = "alias", nullable = false, length = 64)
    private String alias;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 16)
    private IndicatorRole role;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "params", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> params;

    @Column(name = "condition_group", nullable = false)
    private int conditionGroup;
}
