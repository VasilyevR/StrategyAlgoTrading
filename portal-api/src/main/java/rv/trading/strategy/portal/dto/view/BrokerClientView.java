package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.BrokerCode;

public record BrokerClientView(long id, BrokerCode brokerCode, String brokerName, String label, String externalAccountId,
                               String apiKeySuffix, String apiSecretSuffix, boolean paper, String status) {
}
