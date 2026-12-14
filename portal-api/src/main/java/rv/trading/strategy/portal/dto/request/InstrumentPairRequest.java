package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;

import java.math.BigDecimal;

public record InstrumentPairRequest(@Positive long brokerId,
                                    @Positive long baseInstrumentId,
                                    @Positive long quoteInstrumentId,
                                    @NotNull @Size(max = 64) String symbol,
                                    @NotNull InstrumentMarketType marketType,
                                    @Size(max = 64) String externalContractId,
                                    @Size(max = 32) String primaryExchange,
                                    @Positive BigDecimal tickSize,
                                    @Positive BigDecimal stepSize,
                                    @Positive BigDecimal minOrderQty,
                                    @Positive BigDecimal maxOrderQty,
                                    @Positive BigDecimal minNotionalValue,
                                    @Min(1) Integer maxLeverage,
                                    boolean active) {
}
