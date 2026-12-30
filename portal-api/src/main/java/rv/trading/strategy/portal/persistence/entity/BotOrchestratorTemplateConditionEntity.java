package rv.trading.strategy.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;

import java.math.BigDecimal;
import java.util.Map;

@Entity
@Table(name = "bot_orchestrator_template_condition")
@Getter
@Setter
@NoArgsConstructor
public class BotOrchestratorTemplateConditionEntity extends BaseEntity {

    @Column(name = "template_id", nullable = false)
    private Long templateId;

    @Column(name = "condition_group", nullable = false)
    private int conditionGroup = 1;

    @Column(name = "left_indicator_id", nullable = false)
    private Long leftIndicatorId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "left_params", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> leftParams;

    @Column(name = "left_metric_key", nullable = false, length = 64)
    private String leftMetricKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "operator", nullable = false, length = 16)
    private ComparisonOperator operator;

    @Enumerated(EnumType.STRING)
    @Column(name = "right_operand_type", nullable = false, length = 24)
    private OrchestratorRightOperandType rightOperandType;

    @Column(name = "right_threshold", precision = 20, scale = 8)
    private BigDecimal rightThreshold;

    @Column(name = "right_indicator_id")
    private Long rightIndicatorId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "right_params", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> rightParams;

    @Column(name = "right_metric_key", length = 64)
    private String rightMetricKey;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 16)
    private OrchestratorActionType actionType = OrchestratorActionType.ACTIVATE;
}
