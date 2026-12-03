package rv.trading.strategy.engine.core.port.runtime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.WorkerStatusUpdateRequest;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;

final class PortalWorkerStatusReporter {

    private static final Logger LOGGER = LoggerFactory.getLogger(PortalWorkerStatusReporter.class);

    private final ObjectProvider<RestClient> portalApiRestClientProvider;

    PortalWorkerStatusReporter(ObjectProvider<RestClient> portalApiRestClientProvider) {
        this.portalApiRestClientProvider = portalApiRestClientProvider;
    }

    void report(long algotradingId, AlgotradingStatus status, String errorMessage) {
        if (status == null) {
            return;
        }
        RestClient restClient = portalApiRestClientProvider.getIfAvailable();
        if (restClient == null) {
            LOGGER.warn("Portal API client is unavailable; worker status was not reported: algotradingId={}, status={}",
                    algotradingId, status);
            return;
        }
        try {
            restClient.post()
                    .uri(InternalApiPaths.ALGOTRADING_STATUS, algotradingId)
                    .body(new WorkerStatusUpdateRequest(status, errorMessage))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException exception) {
            LOGGER.warn("Failed to report worker status to Portal API: algotradingId={}, status={}, error={}",
                    algotradingId, status, exception.getMessage());
        }
    }
}
