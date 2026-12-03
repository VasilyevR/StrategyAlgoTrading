package rv.trading.strategy.collector.feed;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import rv.trading.strategy.contracts.dto.internal.MarketSubscription;
import rv.trading.strategy.contracts.enums.BrokerCode;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

@Component
public class MarketFeedCoordinator implements SmartLifecycle {

    private static final Logger LOGGER = LoggerFactory.getLogger(MarketFeedCoordinator.class);

    private final MarketSubscriptionPort subscriptionPort;
    private final Map<BrokerCode, ExchangeMarketDataFeed> feeds;
    private final ReentrantLock refreshLock = new ReentrantLock();
    private volatile boolean running;

    public MarketFeedCoordinator(MarketSubscriptionPort subscriptionPort,
                                 List<ExchangeMarketDataFeed> marketDataFeeds) {
        this.subscriptionPort = subscriptionPort;
        this.feeds = new EnumMap<>(BrokerCode.class);
        for (ExchangeMarketDataFeed feed : marketDataFeeds) {
            feeds.put(feed.brokerCode(), feed);
        }
    }

    @Override
    public void start() {
        refreshLock.lock();
        try {
            running = true;
            refreshSubscriptions();
        } finally {
            refreshLock.unlock();
        }
    }

    public void refreshSubscriptions() {
        refreshLock.lock();
        try {
            Map<BrokerCode, List<MarketSubscription>> grouped = groupSubscriptionsByBroker(
                    subscriptionPort.loadSubscriptions());
            updateFeedSubscriptions(grouped);
        } finally {
            refreshLock.unlock();
        }
    }

    private Map<BrokerCode, List<MarketSubscription>> groupSubscriptionsByBroker(
            List<MarketSubscription> subscriptions) {
        EnumMap<BrokerCode, List<MarketSubscription>> grouped = new EnumMap<>(BrokerCode.class);
        for (BrokerCode brokerCode : feeds.keySet()) {
            grouped.put(brokerCode, new ArrayList<>());
        }
        for (MarketSubscription subscription : subscriptions) {
            List<MarketSubscription> brokerSubscriptions = grouped.get(subscription.brokerCode());
            if (brokerSubscriptions == null) {
                LOGGER.warn("Skipping market subscriptions for broker {} because no feed implementation is registered",
                        subscription.brokerCode());
                continue;
            }
            brokerSubscriptions.add(subscription);
        }
        return grouped;
    }

    private void updateFeedSubscriptions(Map<BrokerCode, List<MarketSubscription>> grouped) {
        for (Map.Entry<BrokerCode, ExchangeMarketDataFeed> entry : feeds.entrySet()) {
            entry.getValue().updateSubscriptions(List.copyOf(grouped.get(entry.getKey())));
        }
    }

    @Override
    public void stop() {
        refreshLock.lock();
        try {
            running = false;
            for (ExchangeMarketDataFeed feed : feeds.values()) {
                feed.stop();
            }
        } finally {
            refreshLock.unlock();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
