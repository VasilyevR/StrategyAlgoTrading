package rv.trading.strategy.engine.broker;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.HttpClientErrorException;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.crypto.AesGcmCipher;
import rv.trading.strategy.contracts.dto.internal.EncryptedBrokerCredentialsView;
import rv.trading.strategy.engine.core.adapter.TransientHttpRetry;
import rv.trading.strategy.engine.core.port.credentials.BrokerCredentialsPort;

import java.util.Optional;

@Component
@ConditionalOnProperty(name = "services.portal-api.enabled", havingValue = "true")
public class HttpBrokerCredentialsAdapter implements BrokerCredentialsPort {
    private final RestClient portalApiRestClient;
    private final byte[] masterEncryptionKey;
    private final TransientHttpRetry retry;

    @Autowired
    public HttpBrokerCredentialsAdapter(
            @Qualifier("portalApiRestClient") RestClient portalApiRestClient,
            @Value("${security.crypto.master-key:}") String masterEncryptionKey
    ) {
        this(portalApiRestClient, masterEncryptionKey, TransientHttpRetry.DEFAULT_BACKOFF_MILLIS);
    }

    HttpBrokerCredentialsAdapter(
            RestClient portalApiRestClient,
            String masterEncryptionKey,
            long retryBackoffMillis
    ) {
        this.portalApiRestClient = portalApiRestClient;
        this.masterEncryptionKey = AesGcmCipher.decodeBase64Key(masterEncryptionKey);
        this.retry = new TransientHttpRetry(TransientHttpRetry.DEFAULT_MAX_ATTEMPTS, retryBackoffMillis);
    }

    @Override
    public Optional<DecryptedBrokerCredentials> loadCredentials(long brokerClientId) {
        EncryptedBrokerCredentialsView credentials;
        try {
            credentials = retry.execute(() -> portalApiRestClient.get()
                    .uri(InternalApiPaths.BROKER_CLIENT_CREDENTIALS, brokerClientId)
                    .retrieve()
                    .body(EncryptedBrokerCredentialsView.class));
        } catch (HttpClientErrorException.NotFound exception) {
            return Optional.empty();
        }
        if (credentials == null) {
            throw new IllegalStateException("Portal API returned an empty broker credential response");
        }
        return Optional.of(new DecryptedBrokerCredentials(
                credentials.brokerClientId(),
                credentials.brokerCode(),
                AesGcmCipher.decrypt(credentials.encryptedApiKey(), masterEncryptionKey),
                AesGcmCipher.decrypt(credentials.encryptedApiSecret(), masterEncryptionKey),
                credentials.paper(),
                credentials.externalAccountId(),
                null
        ));
    }
}
