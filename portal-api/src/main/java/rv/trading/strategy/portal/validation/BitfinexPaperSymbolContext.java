package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.BrokerCode;

public record BitfinexPaperSymbolContext(
        BrokerCode brokerCode,
        boolean paper,
        String symbol
) {
}
