package rv.trading.strategy.portal.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import rv.trading.strategy.contracts.event.BotControlEvent;
import rv.trading.strategy.contracts.event.KafkaTopics;

import java.time.Instant;

@Component
public class BotControlEventListener {
    private static final Logger LOGGER = LoggerFactory.getLogger(BotControlEventListener.class);
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public BotControlEventListener(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(AlgotradingControlRequestedEvent event) {
        BotControlEvent message = new BotControlEvent(event.algotradingId(), event.command(), Instant.now());
        kafkaTemplate.send(KafkaTopics.BOT_CONTROL, Long.toString(event.algotradingId()), message)
                .whenComplete((result, exception) -> {
                    if (exception != null) {
                        LOGGER.error("Failed to publish bot control event for algotradingId={}",
                                event.algotradingId(), exception);
                    }
                });
    }
}
