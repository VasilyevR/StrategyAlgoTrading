package rv.trading.strategy.collector.kafka;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import rv.trading.strategy.collector.feed.MarketFeedCoordinator;
import rv.trading.strategy.contracts.enums.BotControlCommand;
import rv.trading.strategy.contracts.event.BotControlEvent;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class BotControlSubscriptionConsumerTest {

    @Mock
    private MarketFeedCoordinator marketFeedCoordinator;

    @Test
    void refreshesSubscriptionsOnReloadParamsCommand() {
        BotControlSubscriptionConsumer consumer = new BotControlSubscriptionConsumer(marketFeedCoordinator);
        BotControlEvent event = Instancio.of(BotControlEvent.class)
                .set(Select.field(BotControlEvent.class, "command"), BotControlCommand.RELOAD_PARAMS)
                .create();

        consumer.onBotControl(event);

        verify(marketFeedCoordinator).refreshSubscriptions();
    }
}
