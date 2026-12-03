package rv.trading.strategy.engine.core.port.credentials;

import rv.trading.strategy.contracts.crypto.AesGcmCipher;
import rv.trading.strategy.engine.broker.BrokerClientEntry;
import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.engine.config.TradingEngineProperties;

import java.util.Optional;

final class ConfiguredBrokerCredentialsAdapter implements BrokerCredentialsPort {

    private final TradingEngineProperties properties;

    ConfiguredBrokerCredentialsAdapter(TradingEngineProperties properties) {
        this.properties = properties;
    }

    @Override
    public Optional<DecryptedBrokerCredentials> loadCredentials(long brokerClientId) {
        return properties.getBrokerClients().stream()
                .filter(entry -> entry.brokerClientId() == brokerClientId)
                .findFirst()
                .map(this::decryptCredentials);
    }

    private DecryptedBrokerCredentials decryptCredentials(BrokerClientEntry entry) {
        if (!entry.encrypted()) {
            return credentialsOf(entry, entry.apiKey(), entry.apiSecret());
        }
        byte[] encryptionKey = AesGcmCipher.decodeBase64Key(properties.getMasterEncryptionKey());
        String apiKey = AesGcmCipher.decrypt(entry.apiKey(), encryptionKey);
        String apiSecret = AesGcmCipher.decrypt(entry.apiSecret(), encryptionKey);
        return credentialsOf(entry, apiKey, apiSecret);
    }

    private static DecryptedBrokerCredentials credentialsOf(BrokerClientEntry entry,
                                                             String apiKey,
                                                             String apiSecret) {
        return new DecryptedBrokerCredentials(entry.brokerClientId(), entry.brokerCode(), apiKey,
                apiSecret, entry.paper(), null, entry.marketCategory());
    }
}
