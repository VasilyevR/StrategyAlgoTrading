package rv.trading.strategy.engine.broker.bitfinex;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class BitfinexSignerTest {

    private static final String API_SECRET = "test-api-secret";

    private static final long NONCE = 1_700_000_000_000_000L;

    private static final String EXPECTED_SIGNATURE =
            "e8150316b96d6c53eee54457c60686b408f8c28d1cec06a4c92f6a8e10d858737dfc9da9c6c542bfe4ef80a27c2b51d5";

    @Test
    void signsPayloadWithHmacSha384HexLowercase() {
        String signature = BitfinexSigner.sign(
                BitfinexEndpoints.WALLETS,
                NONCE,
                BitfinexProtocolConstants.EMPTY_JSON_OBJECT,
                API_SECRET
        );

        assertThat(signature)
                .isEqualTo(EXPECTED_SIGNATURE)
                .matches("[0-9a-f]{96}");
    }

    @Test
    void generatesStrictlyIncreasingUniqueMicrosecondNoncesAcrossVirtualThreads() throws Exception {
        String apiKey = "concurrent-virtual-thread-key";
        int threadCount = 16;
        int iterationsPerThread = 200;
        Set<Long> nonces = ConcurrentHashMap.newKeySet();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < threadCount; t++) {
                futures.add(executor.submit(() -> {
                    long previous = 0L;
                    for (int i = 0; i < iterationsPerThread; i++) {
                        long current = BitfinexSigner.nextNonce(apiKey);
                        assertThat(current).isGreaterThan(previous);
                        assertThat(current).isGreaterThan(1_000_000_000_000_000L);
                        nonces.add(current);
                        previous = current;
                    }
                }));
            }
            for (Future<?> future : futures) {
                future.get();
            }
        }

        assertThat(nonces).hasSize(threadCount * iterationsPerThread);
    }
}
