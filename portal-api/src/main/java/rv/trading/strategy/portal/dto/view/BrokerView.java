package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.BrokerCode;

public record BrokerView(long id, BrokerCode code, String name) {
}
