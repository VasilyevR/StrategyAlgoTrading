package rv.trading.strategy.engine.core.port.runtime;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.WorkerStatusUpdateRequest;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;

@Slf4j
final class PortalWorkerStatusReporter {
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
            log.warn("Portal API client is unavailable; worker status was not reported: algotradingId={}, status={}",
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
            log.warn("Failed to report worker status to Portal API: algotradingId={}, status={}, error={}",
                    algotradingId, status, exception.getMessage());
        }
    }
}
