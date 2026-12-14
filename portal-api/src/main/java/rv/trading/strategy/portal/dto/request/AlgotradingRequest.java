package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.SizingMode;

import java.math.BigDecimal;

public record AlgotradingRequest(@Positive long brokerClientId, @Positive long strategyId,
                                 @Positive long instrumentPairId, @Positive long timeframeId,
                                 @NotNull DirectionMode directionMode, @NotNull SizingMode sizingMode,
                                 @NotNull @Positive BigDecimal orderVolume,
                                 @Min(1) Integer leverage) {
}
