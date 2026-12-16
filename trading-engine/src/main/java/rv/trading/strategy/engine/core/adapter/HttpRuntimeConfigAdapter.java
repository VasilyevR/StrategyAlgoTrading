package rv.trading.strategy.engine.core.adapter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.HttpClientErrorException;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.WorkerStatusUpdateRequest;
import rv.trading.strategy.contracts.dto.internal.WorkerTimeframeUpdateRequest;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;

import java.util.List;
import java.util.Optional;

@Component
@ConditionalOnProperty(name = "services.portal-api.enabled", havingValue = "true")
public class HttpRuntimeConfigAdapter implements RuntimeConfigPort {
    private final RestClient portalApiRestClient;
    private final TransientHttpRetry retry;

    @Autowired
    public HttpRuntimeConfigAdapter(@Qualifier("portalApiRestClient") RestClient portalApiRestClient) {
        this(portalApiRestClient, TransientHttpRetry.DEFAULT_BACKOFF_MILLIS);
    }

    HttpRuntimeConfigAdapter(RestClient portalApiRestClient, long retryBackoffMillis) {
        this.portalApiRestClient = portalApiRestClient;
        this.retry = new TransientHttpRetry(TransientHttpRetry.DEFAULT_MAX_ATTEMPTS, retryBackoffMillis);
    }

    @Override
    public List<AlgotradingRuntimeConfig> loadActiveConfigs() {
        List<AlgotradingRuntimeConfig> configs = retry.execute(() -> portalApiRestClient.get()
                .uri(InternalApiPaths.ACTIVE_ALGOTRADINGS)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                }));
        if (configs == null) {
            throw new IllegalStateException("Portal API returned an empty active algotrading response");
        }
        return configs;
    }

    @Override
    public Optional<AlgotradingRuntimeConfig> loadConfig(long algotradingId) {
        try {
            AlgotradingRuntimeConfig config = retry.execute(() -> portalApiRestClient.get()
                    .uri(InternalApiPaths.ALGOTRADING_BY_ID, algotradingId)
                    .retrieve()
                    .body(AlgotradingRuntimeConfig.class));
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
        retry.executeVoid(() -> portalApiRestClient.post()
                .uri(InternalApiPaths.ALGOTRADING_STATUS, algotradingId)
                .body(new WorkerStatusUpdateRequest(status, errorMessage))
                .retrieve()
                .toBodilessEntity());
    }

    @Override
    public void reportWorkerTimeframe(long algotradingId, TimeframeCode timeframeCode) {
        retry.executeVoid(() -> portalApiRestClient.post()
                .uri(InternalApiPaths.ALGOTRADING_TIMEFRAME, algotradingId)
                .body(new WorkerTimeframeUpdateRequest(timeframeCode))
                .retrieve()
                .toBodilessEntity());
    }
}
