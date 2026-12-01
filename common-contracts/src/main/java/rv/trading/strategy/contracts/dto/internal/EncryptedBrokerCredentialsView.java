package rv.trading.strategy.contracts.dto.internal;

import rv.trading.strategy.contracts.enums.BrokerCode;

public record EncryptedBrokerCredentialsView(
        long brokerClientId,
        BrokerCode brokerCode,
        String encryptedApiKey,
        String encryptedApiSecret,
        boolean paper,
        String externalAccountId
) {
}
