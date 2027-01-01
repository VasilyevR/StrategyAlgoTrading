package rv.trading.strategy.engine.core.sizing;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.engine.core.port.execution.AccountMarginSnapshot;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountMarginGuardTest {

    private final AccountMarginGuard guard = new AccountMarginGuard();

    @Test
    void rejectsWhenRequiredInitialMarginExceedsUsableAvailableBuffer() {
        AlgotradingRuntimeConfig config = runtimeConfig(2, null, null);
        AccountMarginSnapshot snapshot = new AccountMarginSnapshot(
                new BigDecimal("1000"),
                new BigDecimal("100"),
                BigDecimal.ZERO
        );

        assertThatThrownBy(() -> guard.validateMargin(
                config, snapshot, new BigDecimal("2"), new BigDecimal("96")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessageContaining("exceeds usableAvailable=")
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());
    }

    @Test
    void rejectsWhenProjectedInitialMarginExceedsAccountUtilizationCap() {
        AlgotradingRuntimeConfig config = runtimeConfig(3, new BigDecimal("50.00"), null);
        AccountMarginSnapshot snapshot = new AccountMarginSnapshot(
                new BigDecimal("1000"),
                new BigDecimal("600"),
                new BigDecimal("400")
        );

        assertThatThrownBy(() -> guard.validateMargin(
                config, snapshot, new BigDecimal("3"), new BigDecimal("101")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessageContaining("exceeds account cap=")
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());
    }

    @Test
    void rejectsWhenRequiredInitialMarginExceedsBotShareCap() {
        AlgotradingRuntimeConfig config = runtimeConfig(2, null, new BigDecimal("25.00"));
        AccountMarginSnapshot snapshot = new AccountMarginSnapshot(
                new BigDecimal("1000"),
                new BigDecimal("1000"),
                BigDecimal.ZERO
        );

        assertThatThrownBy(() -> guard.validateMargin(
                config, snapshot, new BigDecimal("6"), new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessageContaining("exceeds bot share cap=")
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());
    }

    @Test
    void formatsMarginAmountsToTwoDecimalsInErrorMessages() {
        AlgotradingRuntimeConfig config = runtimeConfig(3, null, null);
        AccountMarginSnapshot snapshot = new AccountMarginSnapshot(
                new BigDecimal("1000"),
                new BigDecimal("100"),
                BigDecimal.ZERO
        );

        assertThatThrownBy(() -> guard.validateMargin(
                config, snapshot, new BigDecimal("10"), new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessage("Margin guard blocked entry: requiredIM=333.33 exceeds usableAvailable=95.00");
    }

    @Test
    void allowsEntryWhenAllChecksPassAndTreatsDefaultShareAsUnlimited() {
        AlgotradingRuntimeConfig config = runtimeConfig(3, new BigDecimal("80.00"), null);
        AccountMarginSnapshot snapshot = new AccountMarginSnapshot(
                new BigDecimal("1000"),
                new BigDecimal("600"),
                new BigDecimal("400")
        );

        assertThat(guard.hasConfiguredLimits(config)).isTrue();
        assertThat(guard.hasConfiguredLimits(runtimeConfig(1, null, new BigDecimal("100.00")))).isFalse();
        assertThatCode(() -> guard.validateMargin(
                config, snapshot, new BigDecimal("9"), new BigDecimal("100")))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsWhenTotalMarginBalanceIsNonPositiveAndCapIsConfigured() {
        AlgotradingRuntimeConfig accountCapConfig = runtimeConfig(2, new BigDecimal("50.00"), null);
        AlgotradingRuntimeConfig botCapConfig = runtimeConfig(2, null, new BigDecimal("50.00"));
        AccountMarginSnapshot snapshot = new AccountMarginSnapshot(
                BigDecimal.ZERO,
                new BigDecimal("1000"),
                BigDecimal.ZERO
        );

        assertThatThrownBy(() -> guard.validateMargin(
                accountCapConfig, snapshot, BigDecimal.ONE, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessageContaining("totalMarginBalance=")
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());
        assertThatThrownBy(() -> guard.validateMargin(
                botCapConfig, snapshot, BigDecimal.ONE, new BigDecimal("100")))
                .isExactlyInstanceOf(OrderSizingException.class)
                .hasMessageContaining("totalMarginBalance=")
                .matches(ex -> ((OrderSizingException) ex).isInsufficientFunds());
    }

    @Test
    void serializesSameBrokerClientAndAllowsParallelDifferentBrokerClients() throws Exception {
        AtomicInteger sameAccountActive = new AtomicInteger();
        AtomicInteger sameAccountMaxConcurrent = new AtomicInteger();
        CountDownLatch differentAccountsEntered = new CountDownLatch(2);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> sameOne = executor.submit(() -> guard.executeWithAccountLock(10L, () -> {
                int current = sameAccountActive.incrementAndGet();
                sameAccountMaxConcurrent.accumulateAndGet(current, Math::max);
                sleepQuietly(80L);
                sameAccountActive.decrementAndGet();
            }));
            Future<?> sameTwo = executor.submit(() -> guard.executeWithAccountLock(10L, () -> {
                int current = sameAccountActive.incrementAndGet();
                sameAccountMaxConcurrent.accumulateAndGet(current, Math::max);
                sleepQuietly(80L);
                sameAccountActive.decrementAndGet();
            }));
            sameOne.get(2, TimeUnit.SECONDS);
            sameTwo.get(2, TimeUnit.SECONDS);

            Future<Boolean> diffOne = executor.submit(() -> guard.executeWithAccountLock(20L, () -> {
                differentAccountsEntered.countDown();
                return awaitQuietly(differentAccountsEntered);
            }));
            Future<Boolean> diffTwo = executor.submit(() -> guard.executeWithAccountLock(21L, () -> {
                differentAccountsEntered.countDown();
                return awaitQuietly(differentAccountsEntered);
            }));

            assertThat(sameAccountMaxConcurrent.get()).isEqualTo(1);
            assertThat(diffOne.get(2, TimeUnit.SECONDS)).isTrue();
            assertThat(diffTwo.get(2, TimeUnit.SECONDS)).isTrue();
        }
    }

    private static AlgotradingRuntimeConfig runtimeConfig(int leverage,
                                                          BigDecimal maxMarginUtilizationPct,
                                                          BigDecimal maxMarginSharePct) {
        return Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "leverage"), leverage)
                .set(Select.field(AlgotradingRuntimeConfig.class, "indicators"), List.of())
                .set(Select.field(AlgotradingRuntimeConfig.class, "orchestrator"), null)
                .set(Select.field(AlgotradingRuntimeConfig.class, "maxMarginUtilizationPct"), maxMarginUtilizationPct)
                .set(Select.field(AlgotradingRuntimeConfig.class, "maxMarginSharePct"), maxMarginSharePct)
                .create();
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean awaitQuietly(CountDownLatch latch) {
        try {
            return latch.await(1, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
