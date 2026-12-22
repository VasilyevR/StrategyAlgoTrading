package rv.trading.strategy.engine.broker.bybit;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.engine.config.TradingEngineProperties;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.QUESTION_MARK;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.X_BAPI_API_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.X_BAPI_RECV_WINDOW;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.X_BAPI_SIGN;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.X_BAPI_TIMESTAMP;
import static rv.trading.strategy.engine.broker.bybit.BybitRequestSettings.DEFAULT_CONNECT_TIMEOUT_MILLIS;
import static rv.trading.strategy.engine.broker.bybit.BybitRequestSettings.DEFAULT_READ_TIMEOUT_MILLIS;

final class BybitSignedHttpClient {

    private final TradingEngineProperties properties;
    private final BybitResponseHandler responseHandler;
    private final RestClient liveRestClient;
    private final RestClient demoRestClient;

    BybitSignedHttpClient(TradingEngineProperties properties, BybitResponseHandler responseHandler) {
        this.properties = properties;
        this.responseHandler = responseHandler;
        JdkClientHttpRequestFactory requestFactory = createRequestFactory(properties);
        liveRestClient = RestClient.builder()
                .baseUrl(properties.getBybitLiveBaseUrl())
                .requestFactory(requestFactory)
                .build();
        demoRestClient = RestClient.builder()
                .baseUrl(properties.getBybitDemoBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    JsonNode get(DecryptedBrokerCredentials credentials,
                 BybitV5Endpoint endpoint,
                 String queryString) {
        return responseHandler.executeWithRetry(() -> sendGet(credentials, endpoint, queryString));
    }

    JsonNode post(DecryptedBrokerCredentials credentials,
                  BybitV5Endpoint endpoint,
                  String jsonBody) {
        return sendPost(credentials, endpoint, jsonBody);
    }

    private JsonNode sendGet(DecryptedBrokerCredentials credentials,
                             BybitV5Endpoint endpoint,
                             String queryString) {
        long timestamp = Instant.now().toEpochMilli();
        String signature = signature(credentials, timestamp, queryString);
        URI uri = URI.create(endpoint.path() + QUESTION_MARK + queryString);
        return restClient(credentials).get()
                .uri(uri)
                .header(X_BAPI_API_KEY, credentials.apiKey())
                .header(X_BAPI_TIMESTAMP, Long.toString(timestamp))
                .header(X_BAPI_RECV_WINDOW, Long.toString(properties.getBybitRecvWindowMillis()))
                .header(X_BAPI_SIGN, signature)
                .retrieve()
                .body(JsonNode.class);
    }

    private JsonNode sendPost(DecryptedBrokerCredentials credentials,
                              BybitV5Endpoint endpoint,
                              String jsonBody) {
        long timestamp = Instant.now().toEpochMilli();
        String signature = signature(credentials, timestamp, jsonBody);
        return restClient(credentials).post()
                .uri(endpoint.path())
                .header(X_BAPI_API_KEY, credentials.apiKey())
                .header(X_BAPI_TIMESTAMP, Long.toString(timestamp))
                .header(X_BAPI_RECV_WINDOW, Long.toString(properties.getBybitRecvWindowMillis()))
                .header(X_BAPI_SIGN, signature)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(jsonBody.getBytes(StandardCharsets.UTF_8))
                .retrieve()
                .body(JsonNode.class);
    }

    private String signature(DecryptedBrokerCredentials credentials, long timestamp, String payload) {
        return BybitV5Signer.sign(credentials.apiKey(), credentials.apiSecret(),
                timestamp, properties.getBybitRecvWindowMillis(), payload);
    }

    private RestClient restClient(DecryptedBrokerCredentials credentials) {
        return credentials.paper() ? demoRestClient : liveRestClient;
    }

    private static JdkClientHttpRequestFactory createRequestFactory(TradingEngineProperties properties) {
        long connectTimeoutMillis = properties.getBybitConnectTimeoutMillis() > 0
                ? properties.getBybitConnectTimeoutMillis()
                : DEFAULT_CONNECT_TIMEOUT_MILLIS;
        long readTimeoutMillis = properties.getBybitReadTimeoutMillis() > 0
                ? properties.getBybitReadTimeoutMillis()
                : DEFAULT_READ_TIMEOUT_MILLIS;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMillis))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMillis));
        return requestFactory;
    }
}
