package rv.trading.strategy.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.SizingMode;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "algotrading")
@Getter
@Setter
@NoArgsConstructor
public class AlgotradingEntity extends BaseEntity {
    @Column(name = "broker_client_id", nullable = false)
    private Long brokerClientId;

    @Column(name = "strategy_id", nullable = false)
    private Long strategyId;

    @Column(name = "instrument_pair_id", nullable = false)
    private Long instrumentPairId;

    @Column(name = "timeframe_id", nullable = false)
    private Long timeframeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction_mode", nullable = false, length = 16)
    private DirectionMode directionMode;

    @Column(name = "order_volume", nullable = false, precision = 20, scale = 8)
    private BigDecimal orderVolume;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private AlgotradingStatus status;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "sizing_mode", nullable = false, length = 24)
    private SizingMode sizingMode;

    @Column(name = "leverage", nullable = false)
    private Integer leverage = 1;

    @Column(name = "max_margin_share_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal maxMarginSharePct = new BigDecimal("100.00");

    @Column(name = "archived_at")
    private Instant archivedAt;
}
