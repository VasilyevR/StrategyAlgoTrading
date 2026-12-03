package rv.trading.strategy.collector.publisher;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.contracts.event.KafkaTopics;
import rv.trading.strategy.contracts.event.TickEvent;

@Component
public class MarketEventPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public MarketEventPublisher(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publish(TickEvent event) {
        publish(KafkaTopics.MARKET_TICKS, event.instrumentPairId(), event);
    }

    public void publish(CandleEvent event) {
        publish(KafkaTopics.MARKET_CANDLES, event.instrumentPairId(), event);
    }

    private void publish(String topic, long instrumentPairId, Object event) {
        Thread currentThread = Thread.currentThread();
        ClassLoader originalClassLoader = currentThread.getContextClassLoader();
        currentThread.setContextClassLoader(KafkaTemplate.class.getClassLoader());

        try {
            kafkaTemplate.send(topic, String.valueOf(instrumentPairId), event);
        } finally {
            currentThread.setContextClassLoader(originalClassLoader);
        }
    }
}
