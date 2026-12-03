package rv.trading.strategy.engine.core.port;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.engine.broker.BrokerClientEntry;
import rv.trading.strategy.engine.config.TradingEngineProperties;
import rv.trading.strategy.engine.core.port.credentials.BrokerCredentialsFallbackConfiguration;
import rv.trading.strategy.engine.core.port.credentials.BrokerCredentialsPort;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionFallbackConfiguration;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;
import rv.trading.strategy.engine.core.port.history.MarketHistoryFallbackConfiguration;
import rv.trading.strategy.engine.core.port.history.MarketHistoryPort;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigFallbackConfiguration;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;

import java.net.http.HttpClient;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PortFallbackConfigurationsTest {

    private static final long ALGOTRADING_ID = 581L;
    private static final long BROKER_CLIENT_ID = 47L;
    private static final String INTERNAL_TOKEN = "test-internal-token";
    private static final String ERROR_MESSAGE = "worker failed";
    private static final String STATUS_ROUTE = InternalApiPaths.ALGOTRADING_STATUS
            .replace("{id}", Long.toString(ALGOTRADING_ID));

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(
                    BrokerCredentialsFallbackConfiguration.class,
                    RuntimeConfigFallbackConfiguration.class,
                    MarketHistoryFallbackConfiguration.class,
                    BrokerExecutionFallbackConfiguration.class);

    private WireMockServer wireMock;

    @BeforeEach
    void startWireMock() {
        wireMock = new WireMockServer(options().dynamicPort());
        wireMock.start();
        wireMock.stubFor(post(STATUS_ROUTE).willReturn(aResponse().withStatus(204)));
    }

    @AfterEach
    void stopWireMock() {
        wireMock.stop();
    }

    @Test
    void createsNamedFallbackBeansForEachPort() {
        contextRunner.withBean(TradingEngineProperties.class, TradingEngineProperties::new).run(context -> {
            assertThat(context).hasBean("brokerCredentialsPort")
                    .hasBean("runtimeConfigPort")
                    .hasBean("marketHistoryPort")
                    .hasBean("brokerExecutionPort");
            assertThat(context.getBean(BrokerCredentialsPort.class).loadCredentials(BROKER_CLIENT_ID))
                    .isEmpty();
            assertThat(context.getBean(MarketHistoryPort.class).loadRecentCandles(
                    9L, TimeframeCode.M1, 25)).isEmpty();
            assertThatThrownBy(() -> context.getBean(BrokerExecutionPort.class)
                    .getAvailableBalance(BROKER_CLIENT_ID, 9L))
                    .isInstanceOf(UnsupportedOperationException.class)
                    .hasMessage("BrokerExecutionPort adapter is not configured");
            assertThatCode(() -> context.getBean(RuntimeConfigPort.class)
                    .reportWorkerStatus(ALGOTRADING_ID, AlgotradingStatus.ERROR, ERROR_MESSAGE))
                    .doesNotThrowAnyException();
        });
    }

    @Test
    void resolvesConfiguredBrokerCredentials() {
        BrokerClientEntry brokerClient = Instancio.of(BrokerClientEntry.class)
                .set(Select.field(BrokerClientEntry.class, "brokerClientId"), BROKER_CLIENT_ID)
                .set(Select.field(BrokerClientEntry.class, "brokerCode"), BrokerCode.BYBIT)
                .set(Select.field(BrokerClientEntry.class, "apiKey"), "configured-api-key")
                .set(Select.field(BrokerClientEntry.class, "apiSecret"), "configured-api-secret")
                .set(Select.field(BrokerClientEntry.class, "encrypted"), false)
                .create();
        TradingEngineProperties properties = new TradingEngineProperties();
        properties.setBrokerClients(List.of(brokerClient));

        contextRunner.withBean(TradingEngineProperties.class, () -> properties).run(context ->
            assertThat(context.getBean(BrokerCredentialsPort.class).loadCredentials(BROKER_CLIENT_ID))
                    .hasValueSatisfying(credentials -> {
                        assertThat(credentials.apiKey()).isEqualTo("configured-api-key");
                        assertThat(credentials.apiSecret()).isEqualTo("configured-api-secret");
                        assertThat(credentials.brokerCode()).isEqualTo(BrokerCode.BYBIT);
                    }));
    }

    @Test
    void reportsWorkerStatusToPortalApiWithInternalToken() {
        contextRunner.withBean(TradingEngineProperties.class, TradingEngineProperties::new)
                .withBean("portalApiRestClient", RestClient.class, this::portalApiRestClient)
                .run(context -> context.getBean(RuntimeConfigPort.class)
                        .reportWorkerStatus(ALGOTRADING_ID, AlgotradingStatus.ERROR, ERROR_MESSAGE));

        wireMock.verify(postRequestedFor(urlEqualTo(STATUS_ROUTE))
                .withHeader(InternalApiHeaders.INTERNAL_TOKEN, equalTo(INTERNAL_TOKEN))
                .withRequestBody(matchingJsonPath("$.status", equalTo(AlgotradingStatus.ERROR.name())))
                .withRequestBody(matchingJsonPath("$.errorMessage", equalTo(ERROR_MESSAGE))));
    }

    private RestClient portalApiRestClient() {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build());
        return RestClient.builder()
                .baseUrl(wireMock.baseUrl())
                .requestFactory(requestFactory)
                .defaultHeader(InternalApiHeaders.INTERNAL_TOKEN, INTERNAL_TOKEN)
                .build();
    }
}
