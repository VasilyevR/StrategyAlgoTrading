package rv.trading.strategy.engine.broker.bitfinex;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.engine.config.TradingEngineProperties;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.HEADER_API_KEY;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.HEADER_NONCE;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.HEADER_SIGNATURE;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexRequestSettings.DEFAULT_CONNECT_TIMEOUT_MILLIS;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexRequestSettings.DEFAULT_READ_TIMEOUT_MILLIS;

final class BitfinexSignedHttpClient {

    private final ConcurrentHashMap<String, ReentrantLock> locksByApiKey = new ConcurrentHashMap<>();

    private final RestClient restClient;

    private final JsonMapper jsonMapper;

    BitfinexSignedHttpClient(TradingEngineProperties properties, JsonMapper jsonMapper) {
        this(createRestClient(properties), jsonMapper);
    }

    BitfinexSignedHttpClient(RestClient restClient, JsonMapper jsonMapper) {
        this.restClient = restClient;
        this.jsonMapper = jsonMapper;
    }

    JsonNode post(DecryptedBrokerCredentials credentials, String path, String jsonBody) {
        ReentrantLock keyLock = locksByApiKey.computeIfAbsent(credentials.apiKey(), key -> new ReentrantLock());
        keyLock.lock();
        try {
            long nonce = BitfinexSigner.nextNonce(credentials.apiKey());
            String signature = BitfinexSigner.sign(path, nonce, jsonBody, credentials.apiSecret());
            return restClient.post()
                    .uri(path)
                    .header(HEADER_API_KEY, credentials.apiKey())
                    .header(HEADER_NONCE, Long.toString(nonce))
                    .header(HEADER_SIGNATURE, signature)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .body(jsonBody.getBytes(StandardCharsets.UTF_8))
                    .exchange((request, response) -> parseResponse(response));
        } finally {
            keyLock.unlock();
        }
    }

    private JsonNode parseResponse(ClientHttpResponse response) throws IOException {
        byte[] bytes = response.getBody().readAllBytes();
        String body = new String(bytes, StandardCharsets.UTF_8);
        if (body.isBlank()) {
            if (response.getStatusCode().isError()) {
                throw new IllegalStateException("Bitfinex HTTP error with empty body: " + response.getStatusCode());
            }
            return null;
        }
        try {
            return jsonMapper.readTree(body);
        } catch (RuntimeException parseException) {
            if (response.getStatusCode().isError()) {
                throw new IllegalStateException(
                        "Bitfinex HTTP error " + response.getStatusCode() + ": " + body, parseException);
            }
            throw parseException;
        }
    }

    private static RestClient createRestClient(TradingEngineProperties properties) {
        long connectTimeoutMillis = properties.getBitfinexConnectTimeoutMillis() > 0
                ? properties.getBitfinexConnectTimeoutMillis()
                : DEFAULT_CONNECT_TIMEOUT_MILLIS;
        long readTimeoutMillis = properties.getBitfinexReadTimeoutMillis() > 0
                ? properties.getBitfinexReadTimeoutMillis()
                : DEFAULT_READ_TIMEOUT_MILLIS;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMillis))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMillis));
        return RestClient.builder()
                .baseUrl(properties.getBitfinexBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }
}
