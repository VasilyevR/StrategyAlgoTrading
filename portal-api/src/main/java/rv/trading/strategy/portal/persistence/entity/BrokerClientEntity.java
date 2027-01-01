package rv.trading.strategy.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import rv.trading.strategy.contracts.enums.BrokerClientStatus;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "broker_client")
@Getter
@Setter
@NoArgsConstructor
public class BrokerClientEntity extends BaseEntity {
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "broker_id", nullable = false)
    private Long brokerId;

    @Column(name = "label", nullable = false, length = 100)
    private String label;

    @Column(name = "external_account_id", length = 64)
    private String externalAccountId;

    @Column(name = "encrypted_api_key", nullable = false, columnDefinition = "text")
    private String encryptedApiKey;

    @Column(name = "encrypted_api_secret", nullable = false, columnDefinition = "text")
    private String encryptedApiSecret;

    @Column(name = "is_paper", nullable = false)
    private boolean paper;

    @Column(name = "max_margin_utilization_pct", precision = 5, scale = 2)
    private BigDecimal maxMarginUtilizationPct;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private BrokerClientStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
