package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.InstrumentMarketType;

import java.math.BigDecimal;

public record InstrumentPairView(long id, long brokerId, long baseInstrumentId, long quoteInstrumentId,
                                 String symbol, InstrumentMarketType marketType, String externalContractId,
                                 String primaryExchange, BigDecimal tickSize, BigDecimal stepSize,
                                 BigDecimal minOrderQty, BigDecimal maxOrderQty, BigDecimal minNotionalValue,
                                 Integer maxLeverage, boolean active) {
}
