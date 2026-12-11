package rv.trading.strategy.engine.core.adapter;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.testcontainers.shaded.org.awaitility.Awaitility;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransientHttpRetryTest {

    @Test
    void recoversAcrossResourceAccessAndServerErrors() {
        TransientHttpRetry retry = new TransientHttpRetry(3, 0L);
        AtomicInteger attempts = new AtomicInteger();

        String result = retry.execute(() -> {
            int attempt = attempts.incrementAndGet();
            if (attempt == 1) {
                throw new ResourceAccessException("connection refused");
            }
            if (attempt == 2) {
                throw new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE, "restarting");
            }
            return "ok";
        });

        assertThat(result).isEqualTo("ok");
        assertThat(attempts.get()).isEqualTo(3);
    }

    @Test
    void exhaustsAfterMaxAttemptsAndRethrowsLastTransientException() {
        TransientHttpRetry retry = new TransientHttpRetry(3, 0L);
        AtomicInteger attempts = new AtomicInteger();

        assertThatThrownBy(() -> retry.execute(() -> {
            attempts.incrementAndGet();
            throw new HttpServerErrorException(HttpStatus.BAD_GATEWAY, "unavailable");
        }))
                .isInstanceOf(HttpServerErrorException.class);

        assertThat(attempts.get()).isEqualTo(3);
    }

    @Test
    void interruptionDuringBackoffRestoresInterruptFlagAndExits() throws InterruptedException {
        TransientHttpRetry retry = new TransientHttpRetry(3, 5_000L);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        AtomicBoolean interruptedAfterExit = new AtomicBoolean(false);
        AtomicReference<Throwable> thrown = new AtomicReference<>();

        Thread virtualThread = Thread.ofVirtual().start(() -> {
            try {
                retry.execute(() -> {
                    started.countDown();
                    throw new ResourceAccessException("timeout");
                });
            } catch (Throwable error) {
                thrown.set(error);
                interruptedAfterExit.set(Thread.currentThread().isInterrupted());
            } finally {
                finished.countDown();
            }
        });

        assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();
        Awaitility.await().atMost(Duration.ofSeconds(2))
                .until(() -> virtualThread.getState() == Thread.State.TIMED_WAITING);
        virtualThread.interrupt();
        assertThat(finished.await(2, TimeUnit.SECONDS)).isTrue();

        assertThat(thrown.get()).isInstanceOf(IllegalStateException.class);
        assertThat(interruptedAfterExit.get()).isTrue();
    }
}
