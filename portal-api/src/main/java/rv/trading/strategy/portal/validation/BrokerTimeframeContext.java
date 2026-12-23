package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;

public record BrokerTimeframeContext(
        BrokerCode brokerCode,
        TimeframeCode timeframeCode
) {
}
