package rv.trading.strategy.collector.feed;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "services.portal-api.enabled", havingValue = "true")
public class MarketSubscriptionSyncScheduler {

    private final MarketFeedCoordinator marketFeedCoordinator;

    public MarketSubscriptionSyncScheduler(MarketFeedCoordinator marketFeedCoordinator) {
        this.marketFeedCoordinator = marketFeedCoordinator;
    }

    @Scheduled(fixedDelayString = "${market-collector.subscription-sync-interval-millis:15000}")
    public void refreshSubscriptions() {
        marketFeedCoordinator.refreshSubscriptions();
    }
}
