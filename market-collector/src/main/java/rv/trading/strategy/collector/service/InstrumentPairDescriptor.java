package rv.trading.strategy.collector.service;

import rv.trading.strategy.contracts.enums.BrokerCode;

public record InstrumentPairDescriptor(
        BrokerCode brokerCode,
        String symbol,
        String marketCategory
) {
}
