package rv.trading.strategy.engine.core.port.credentials;

import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;

import java.util.Optional;

public interface BrokerCredentialsPort {

    Optional<DecryptedBrokerCredentials> loadCredentials(long brokerClientId);
}
