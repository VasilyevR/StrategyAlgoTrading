package rv.trading.strategy.collector.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "candle_coverage")
public class CandleCoverageEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "instrument_pair_id", nullable = false)
    private Long instrumentPairId;

    @Column(name = "timeframe_id", nullable = false)
    private Long timeframeId;

    @Column(name = "covered_from", nullable = false)
    private Instant coveredFrom;

    @Column(name = "covered_to", nullable = false)
    private Instant coveredTo;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getInstrumentPairId() {
        return instrumentPairId;
    }

    public void setInstrumentPairId(Long instrumentPairId) {
        this.instrumentPairId = instrumentPairId;
    }

    public Long getTimeframeId() {
        return timeframeId;
    }

    public void setTimeframeId(Long timeframeId) {
        this.timeframeId = timeframeId;
    }

    public Instant getCoveredFrom() {
        return coveredFrom;
    }

    public void setCoveredFrom(Instant coveredFrom) {
        this.coveredFrom = coveredFrom;
    }

    public Instant getCoveredTo() {
        return coveredTo;
    }

    public void setCoveredTo(Instant coveredTo) {
        this.coveredTo = coveredTo;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
