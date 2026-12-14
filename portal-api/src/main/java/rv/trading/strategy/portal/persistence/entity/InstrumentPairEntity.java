package rv.trading.strategy.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;

import java.math.BigDecimal;

@Entity
@Table(name = "instrument_pair")
@Getter
@Setter
@NoArgsConstructor
public class InstrumentPairEntity extends BaseEntity {
    @Column(name = "broker_id", nullable = false)
    private Long brokerId;

    @Column(name = "base_instrument_id", nullable = false)
    private Long baseInstrumentId;

    @Column(name = "quote_instrument_id", nullable = false)
    private Long quoteInstrumentId;

    @Column(name = "symbol", nullable = false, length = 64)
    private String symbol;

    @Enumerated(EnumType.STRING)
    @Column(name = "market_type", nullable = false, length = 32)
    private InstrumentMarketType marketType;

    @Column(name = "external_contract_id", length = 64)
    private String externalContractId;

    @Column(name = "primary_exchange", length = 32)
    private String primaryExchange;

    @Column(name = "tick_size", nullable = false, precision = 20, scale = 8)
    private BigDecimal tickSize;

    @Column(name = "step_size", nullable = false, precision = 20, scale = 8)
    private BigDecimal stepSize;

    @Column(name = "min_order_qty", precision = 20, scale = 8)
    private BigDecimal minOrderQty;

    @Column(name = "max_order_qty", precision = 20, scale = 8)
    private BigDecimal maxOrderQty;

    @Column(name = "min_notional_value", precision = 20, scale = 8)
    private BigDecimal minNotionalValue;

    @Column(name = "max_leverage")
    private Integer maxLeverage;

    @Column(name = "active", nullable = false)
    private boolean active;
}
