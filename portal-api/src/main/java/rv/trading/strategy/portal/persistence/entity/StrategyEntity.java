package rv.trading.strategy.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import rv.trading.strategy.contracts.enums.ExitMode;

import java.time.Instant;

@Entity
@Table(name = "strategy")
@Getter
@Setter
@NoArgsConstructor
public class StrategyEntity extends BaseEntity {
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "exit_mode", nullable = false, length = 24)
    private ExitMode exitMode;
}
