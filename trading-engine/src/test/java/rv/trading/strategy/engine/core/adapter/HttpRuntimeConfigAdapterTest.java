package rv.trading.strategy.engine.core.adapter;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.net.http.HttpClient;
import java.util.Optional;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpRuntimeConfigAdapterTest {
    private static final String INTERNAL_TOKEN = "portal-shared-token";
    private static final long ALGOTRADING_ID = 42L;
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().findAndAddModules().build();

    private WireMockServer wireMock;
    private HttpRuntimeConfigAdapter adapter;
    private AlgotradingRuntimeConfig config;

    @BeforeEach
    void setUp() {
        wireMock = new WireMockServer(options().dynamicPort());
        wireMock.start();
        config = Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "algotradingId"), ALGOTRADING_ID)
                .set(Select.field(AlgotradingRuntimeConfig.class, "indicators"), List.of())
                .set(Select.field(AlgotradingRuntimeConfig.class, "orchestrator"), null)
                .create();
        RestClient restClient = RestClient.builder()
                .baseUrl(wireMock.baseUrl())
                .requestFactory(new JdkClientHttpRequestFactory(
                        HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()))
                .defaultHeader(InternalApiHeaders.INTERNAL_TOKEN, INTERNAL_TOKEN)
                .build();
        adapter = new HttpRuntimeConfigAdapter(restClient, 0L);
    }

    @AfterEach
    void tearDown() {
        wireMock.stop();
    }

    @Test
    void loadActiveConfigsRetriesOnServerErrorAndSucceeds() {
        wireMock.stubFor(get(urlPathEqualTo(InternalApiPaths.ACTIVE_ALGOTRADINGS))
                .inScenario("active-retry")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(503))
                .willSetStateTo("ok"));
        wireMock.stubFor(get(urlPathEqualTo(InternalApiPaths.ACTIVE_ALGOTRADINGS))
                .inScenario("active-retry")
                .whenScenarioStateIs("ok")
                .willReturn(aResponse().withStatus(200)
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody(JSON_MAPPER.writeValueAsString(List.of(config)))));

        List<AlgotradingRuntimeConfig> result = adapter.loadActiveConfigs();

        assertThat(result).containsExactly(config);
        wireMock.verify(2, getRequestedFor(urlPathEqualTo(InternalApiPaths.ACTIVE_ALGOTRADINGS)));
    }

    @Test
    void loadConfigDoesNotRetryOnNotFound() {
        String path = InternalApiPaths.ALGOTRADING_BY_ID.replace("{id}", Long.toString(ALGOTRADING_ID));
        wireMock.stubFor(get(urlPathEqualTo(path))
                .willReturn(aResponse().withStatus(404)));

        Optional<AlgotradingRuntimeConfig> result = adapter.loadConfig(ALGOTRADING_ID);

        assertThat(result).isEmpty();
        wireMock.verify(1, getRequestedFor(urlPathEqualTo(path)));
    }

    @Test
    void reportWorkerStatusRetriesOnServerErrorAndSucceeds() {
        String path = InternalApiPaths.ALGOTRADING_STATUS.replace("{id}", Long.toString(ALGOTRADING_ID));
        wireMock.stubFor(post(urlPathEqualTo(path))
                .inScenario("status-retry")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(502))
                .willSetStateTo("ok"));
        wireMock.stubFor(post(urlPathEqualTo(path))
                .inScenario("status-retry")
                .whenScenarioStateIs("ok")
                .willReturn(aResponse().withStatus(200)));

        adapter.reportWorkerStatus(ALGOTRADING_ID, AlgotradingStatus.ACTIVE, null);

        wireMock.verify(2, postRequestedFor(urlPathEqualTo(path)));
    }

    @Test
    void loadActiveConfigsRetriesOnResourceAccessException() {
        int closedPort = wireMock.port();
        wireMock.stop();
        RestClient closedClient = RestClient.builder()
                .baseUrl("http://127.0.0.1:" + closedPort)
                .build();
        HttpRuntimeConfigAdapter failingAdapter = new HttpRuntimeConfigAdapter(closedClient, 0L);

        assertThatThrownBy(failingAdapter::loadActiveConfigs)
                .isInstanceOf(ResourceAccessException.class);
    }
}
