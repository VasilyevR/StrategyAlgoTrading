package rv.trading.strategy.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import rv.trading.strategy.contracts.enums.TimeframeCode;

@Entity
@Table(name = "timeframe")
@Getter
@Setter
@NoArgsConstructor
public class TimeframeEntity extends BaseEntity {
    @Enumerated(EnumType.STRING)
    @Column(name = "code", nullable = false, unique = true, length = 16)
    private TimeframeCode code;

    @Column(name = "duration_seconds", nullable = false)
    private int durationSeconds;
}
