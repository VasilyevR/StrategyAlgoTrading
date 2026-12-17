package rv.trading.strategy.collector.kafka;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import rv.trading.strategy.collector.feed.MarketFeedCoordinator;
import rv.trading.strategy.contracts.enums.BotControlCommand;
import rv.trading.strategy.contracts.event.BotControlEvent;
import rv.trading.strategy.contracts.event.KafkaTopics;

@Component
@ConditionalOnProperty(name = "services.portal-api.enabled", havingValue = "true")
public class BotControlSubscriptionConsumer {

    private final MarketFeedCoordinator marketFeedCoordinator;

    public BotControlSubscriptionConsumer(MarketFeedCoordinator marketFeedCoordinator) {
        this.marketFeedCoordinator = marketFeedCoordinator;
    }

    @KafkaListener(topics = KafkaTopics.BOT_CONTROL,
            properties = "spring.json.value.default.type=rv.trading.strategy.contracts.event.BotControlEvent")
    public void onBotControl(BotControlEvent event) {
        if (event.command() == BotControlCommand.START
                || event.command() == BotControlCommand.STOP
                || event.command() == BotControlCommand.RELOAD_PARAMS) {
            marketFeedCoordinator.refreshSubscriptions();
        }
    }
}
