package rv.trading.strategy.engine.core.adapter;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.HttpClientErrorException;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.WorkerStatusUpdateRequest;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;

import java.util.List;
import java.util.Optional;

@Component
@ConditionalOnProperty(name = "services.portal-api.enabled", havingValue = "true")
public class HttpRuntimeConfigAdapter implements RuntimeConfigPort {
    private final RestClient portalApiRestClient;

    public HttpRuntimeConfigAdapter(@Qualifier("portalApiRestClient") RestClient portalApiRestClient) {
        this.portalApiRestClient = portalApiRestClient;
    }

    @Override
    public List<AlgotradingRuntimeConfig> loadActiveConfigs() {
        List<AlgotradingRuntimeConfig> configs = portalApiRestClient.get()
                .uri(InternalApiPaths.ACTIVE_ALGOTRADINGS)
                .retrieve()
                .body(new ParameterizedTypeReference<>() { });
        if (configs == null) {
            throw new IllegalStateException("Portal API returned an empty active algotrading response");
        }
        return configs;
    }

    @Override
    public Optional<AlgotradingRuntimeConfig> loadConfig(long algotradingId) {
        try {
            AlgotradingRuntimeConfig config = portalApiRestClient.get()
                    .uri(InternalApiPaths.ALGOTRADING_BY_ID, algotradingId)
                    .retrieve()
                    .body(AlgotradingRuntimeConfig.class);
            if (config == null) {
                throw new IllegalStateException("Portal API returned an empty algotrading response");
            }
            return Optional.of(config);
        } catch (HttpClientErrorException.NotFound exception) {
            return Optional.empty();
        }
    }

    @Override
    public void reportWorkerStatus(long algotradingId, AlgotradingStatus status, String errorMessage) {
        portalApiRestClient.post()
                .uri(InternalApiPaths.ALGOTRADING_STATUS, algotradingId)
                .body(new WorkerStatusUpdateRequest(status, errorMessage))
                .retrieve()
                .toBodilessEntity();
    }
}
