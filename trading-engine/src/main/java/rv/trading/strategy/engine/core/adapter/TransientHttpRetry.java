package rv.trading.strategy.engine.core.adapter;

import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.util.function.Supplier;

public final class TransientHttpRetry {
    public static final int DEFAULT_MAX_ATTEMPTS = 3;
    public static final long DEFAULT_BACKOFF_MILLIS = 300L;

    private final int maxAttempts;
    private final long backoffMillis;

    public TransientHttpRetry() {
        this(DEFAULT_MAX_ATTEMPTS, DEFAULT_BACKOFF_MILLIS);
    }

    public TransientHttpRetry(int maxAttempts, long backoffMillis) {
        this.maxAttempts = Math.max(1, maxAttempts);
        this.backoffMillis = Math.max(0L, backoffMillis);
    }

    public <T> T execute(Supplier<T> action) {
        for (int attempt = 1; ; attempt++) {
            try {
                return action.get();
            } catch (ResourceAccessException | HttpServerErrorException exception) {
                if (attempt >= maxAttempts || Thread.currentThread().isInterrupted()) {
                    throw exception;
                }
                sleepBeforeRetry(attempt, exception);
            }
        }
    }

    public void executeVoid(Runnable action) {
        execute(() -> {
            action.run();
            return null;
        });
    }

    private void sleepBeforeRetry(int attempt, RuntimeException lastException) {
        if (backoffMillis <= 0L) {
            return;
        }
        try {
            Thread.sleep(backoffMillis * attempt);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            IllegalStateException stateException = new IllegalStateException(
                    "Interrupted while retrying transient HTTP call", lastException);
            stateException.addSuppressed(interrupted);
            throw stateException;
        }
    }
}
