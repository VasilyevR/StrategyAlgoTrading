package rv.trading.strategy.collector.publisher;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.security.oauthbearer.DefaultJwtRetriever;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.contracts.event.KafkaTopics;
import rv.trading.strategy.contracts.event.TickEvent;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class MarketEventPublisherKafkaTest {

    private static final Duration CONSUMER_POLL_TIMEOUT = Duration.ofSeconds(10);

    private static final int EXPECTED_MARKET_EVENT_COUNT = 2;

    @Container
    private static final KafkaContainer KAFKA = new KafkaContainer(
            DockerImageName.parse("apache/kafka-native:3.8.0"));

    @Test
    void initializesProducerAndPublishesMarketEventsFromRestrictedContextClassLoader() {
        TickEvent tickEvent = Instancio.create(TickEvent.class);
        CandleEvent event = Instancio.create(CandleEvent.class);
        DefaultKafkaProducerFactory<String, Object> producerFactory = new DefaultKafkaProducerFactory<>(
                producerProperties(), new StringSerializer(),
                new JacksonJsonSerializer<>(JsonMapper.builder().build()));
        MarketEventPublisher publisher = new MarketEventPublisher(new KafkaTemplate<>(producerFactory));

        try (KafkaConsumer<String, byte[]> consumer = new KafkaConsumer<>(consumerProperties())) {
            consumer.subscribe(List.of(KafkaTopics.MARKET_TICKS, KafkaTopics.MARKET_CANDLES));
            consumer.poll(Duration.ofMillis(100));

            publishWithRestrictedContextClassLoader(publisher, target -> target.publish(tickEvent));
            publishWithRestrictedContextClassLoader(publisher, target -> target.publish(event));

            ConsumerRecords<String, byte[]> records = pollForRecords(consumer);

            assertThat(records).hasSize(EXPECTED_MARKET_EVENT_COUNT);
            assertThat(records.records(KafkaTopics.MARKET_TICKS)).singleElement().satisfies(record -> {
                assertThat(record.key()).isEqualTo(String.valueOf(tickEvent.instrumentPairId()));
                assertThat(new String(record.value(), StandardCharsets.UTF_8)).contains(tickEvent.symbol());
            });
            assertThat(records.records(KafkaTopics.MARKET_CANDLES)).singleElement().satisfies(record -> {
                assertThat(record.key()).isEqualTo(String.valueOf(event.instrumentPairId()));
                assertThat(new String(record.value(), StandardCharsets.UTF_8)).contains(event.symbol());
            });
        } finally {
            producerFactory.destroy();
        }
    }

    private void publishWithRestrictedContextClassLoader(MarketEventPublisher publisher,
                                                         Consumer<MarketEventPublisher> publish) {
        Thread currentThread = Thread.currentThread();
        ClassLoader originalClassLoader = currentThread.getContextClassLoader();
        ClassLoader restrictedClassLoader = new ClassLoader(originalClassLoader) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.equals(DefaultJwtRetriever.class.getName())) {
                    throw new ClassNotFoundException(name);
                }

                return super.loadClass(name, resolve);
            }
        };
        currentThread.setContextClassLoader(restrictedClassLoader);

        try {
            publish.accept(publisher);
            assertThat(currentThread.getContextClassLoader()).isSameAs(restrictedClassLoader);
        } finally {
            currentThread.setContextClassLoader(originalClassLoader);
        }
    }

    private Map<String, Object> producerProperties() {
        Map<String, Object> properties = new HashMap<>();
        properties.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        return properties;
    }

    private Map<String, Object> consumerProperties() {
        Map<String, Object> properties = new HashMap<>();
        properties.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        properties.put(ConsumerConfig.GROUP_ID_CONFIG, UUID.randomUUID().toString());
        properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        properties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        properties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
        return properties;
    }

    private ConsumerRecords<String, byte[]> pollForRecords(KafkaConsumer<String, byte[]> consumer) {
        long deadline = System.nanoTime() + CONSUMER_POLL_TIMEOUT.toNanos();
        ConsumerRecords<String, byte[]> records = ConsumerRecords.empty();

        while (records.count() < EXPECTED_MARKET_EVENT_COUNT && System.nanoTime() < deadline) {
            records = consumer.poll(Duration.ofMillis(100));
        }

        return records;
    }
}
