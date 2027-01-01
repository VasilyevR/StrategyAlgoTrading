package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.SizingMode;

import java.math.BigDecimal;
import java.time.Instant;

public record AlgotradingView(long id, long brokerClientId, long strategyId, long instrumentPairId,
                              long timeframeId, DirectionMode directionMode, SizingMode sizingMode,
                              BigDecimal orderVolume, Integer leverage, AlgotradingStatus status,
                              String errorMessage, Instant createdAt, Instant updatedAt, Instant archivedAt,
                              BigDecimal maxMarginSharePct) {

    public AlgotradingView(
            long id,
            long brokerClientId,
            long strategyId,
            long instrumentPairId,
            long timeframeId,
            DirectionMode directionMode,
            SizingMode sizingMode,
            BigDecimal orderVolume,
            Integer leverage,
            AlgotradingStatus status,
            String errorMessage,
            Instant createdAt,
            Instant updatedAt,
            Instant archivedAt
    ) {
        this(id, brokerClientId, strategyId, instrumentPairId, timeframeId, directionMode, sizingMode,
                orderVolume, leverage, status, errorMessage, createdAt, updatedAt, archivedAt,
                new BigDecimal("100.00"));
    }
}
