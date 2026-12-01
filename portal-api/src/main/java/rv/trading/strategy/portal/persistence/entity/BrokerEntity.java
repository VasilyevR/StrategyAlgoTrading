package rv.trading.strategy.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import rv.trading.strategy.contracts.enums.BrokerCode;

@Entity
@Table(name = "broker")
@Getter
@Setter
@NoArgsConstructor
public class BrokerEntity extends BaseEntity {
    @Enumerated(EnumType.STRING)
    @Column(name = "code", nullable = false, unique = true, length = 32)
    private BrokerCode code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;
}
