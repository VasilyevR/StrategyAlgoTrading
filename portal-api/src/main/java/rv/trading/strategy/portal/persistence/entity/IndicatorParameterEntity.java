package rv.trading.strategy.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import rv.trading.strategy.contracts.enums.IndicatorParameterDataType;

import java.util.List;

@Entity
@Table(name = "indicator_parameter")
@Getter
@Setter
@NoArgsConstructor
public class IndicatorParameterEntity extends BaseEntity {
    @Column(name = "indicator_id", nullable = false)
    private Long indicatorId;

    @Column(name = "param_key", nullable = false, length = 64)
    private String paramKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "data_type", nullable = false, length = 24)
    private IndicatorParameterDataType dataType;

    @Column(name = "default_value", nullable = false, length = 64)
    private String defaultValue;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "allowed_values", columnDefinition = "jsonb")
    private List<String> allowedValues;

    @Column(name = "description", length = 255)
    private String description;
}
