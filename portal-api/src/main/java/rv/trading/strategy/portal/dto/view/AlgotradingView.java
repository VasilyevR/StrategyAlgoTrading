package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.SizingMode;

import java.math.BigDecimal;
import java.time.Instant;

public record AlgotradingView(long id, long brokerClientId, long strategyId, long instrumentPairId,
                              long timeframeId, DirectionMode directionMode, SizingMode sizingMode,
                              BigDecimal orderVolume, Integer leverage, AlgotradingStatus status,
                              String errorMessage, Instant createdAt, Instant updatedAt, Instant archivedAt) {
}
