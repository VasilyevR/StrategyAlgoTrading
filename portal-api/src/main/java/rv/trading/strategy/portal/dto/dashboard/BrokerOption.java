package rv.trading.strategy.portal.dto.dashboard;

import rv.trading.strategy.contracts.enums.BrokerCode;

public record BrokerOption(
        BrokerCode code,
        String name
) {
}
