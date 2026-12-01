package rv.trading.strategy.collector.feed;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.MarketSubscription;

import java.util.List;

@Component
@ConditionalOnProperty(name = "services.portal-api.enabled", havingValue = "true")
public class HttpMarketSubscriptionAdapter implements MarketSubscriptionPort {
    private final RestClient portalApiRestClient;

    public HttpMarketSubscriptionAdapter(@Qualifier("portalApiRestClient") RestClient portalApiRestClient) {
        this.portalApiRestClient = portalApiRestClient;
    }

    @Override
    public List<MarketSubscription> loadSubscriptions() {
        List<MarketSubscription> subscriptions = portalApiRestClient.get()
                .uri(InternalApiPaths.SUBSCRIPTIONS)
                .retrieve()
                .body(new ParameterizedTypeReference<>() { });
        if (subscriptions == null) {
            throw new IllegalStateException("Portal API returned an empty subscription response");
        }
        return subscriptions;
    }
}
