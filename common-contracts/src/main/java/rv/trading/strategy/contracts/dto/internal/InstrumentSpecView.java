package rv.trading.strategy.contracts.dto.internal;

import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;

import java.math.BigDecimal;

public record InstrumentSpecView(BrokerCode brokerCode, String symbol, InstrumentMarketType marketType,
                                 BigDecimal tickSize, BigDecimal stepSize, BigDecimal minOrderQty,
                                 BigDecimal maxOrderQty, BigDecimal minNotionalValue, Integer maxLeverage) {
}
