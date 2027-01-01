package rv.trading.strategy.engine.core.sizing;

import org.springframework.stereotype.Component;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.engine.core.port.execution.AccountMarginSnapshot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

@Component
public class AccountMarginGuard {

    private static final BigDecimal AVAILABLE_BALANCE_BUFFER = new BigDecimal("0.95");

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final ConcurrentHashMap<Long, ReentrantLock> accountLocks = new ConcurrentHashMap<>();

    public <T> T executeWithAccountLock(long brokerClientId, Supplier<T> action) {
        ReentrantLock lock = accountLocks.computeIfAbsent(brokerClientId, ignored -> new ReentrantLock());
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    public void executeWithAccountLock(long brokerClientId, Runnable action) {
        executeWithAccountLock(brokerClientId, () -> {
            action.run();
            return null;
        });
    }

    public boolean hasConfiguredLimits(AlgotradingRuntimeConfig config) {
        return config.maxMarginUtilizationPct() != null
                || config.effectiveMaxMarginSharePct().compareTo(HUNDRED) < 0;
    }

    public void validateMargin(AlgotradingRuntimeConfig config,
                               AccountMarginSnapshot snapshot,
                               BigDecimal quantity,
                               BigDecimal entryPrice) {
        BigDecimal leverage = BigDecimal.valueOf(config.effectiveLeverage());
        BigDecimal notional = quantity.multiply(entryPrice);
        BigDecimal requiredIm = notional.divide(leverage, 12, RoundingMode.HALF_UP);

        BigDecimal availableBalance = nonNullOrZero(snapshot.availableBalance());
        BigDecimal usableAvailable = availableBalance.multiply(AVAILABLE_BALANCE_BUFFER);
        if (requiredIm.compareTo(usableAvailable) > 0) {
            throw new OrderSizingException(
                    "Margin guard blocked entry: requiredIM=" + formatAmount(requiredIm)
                            + " exceeds usableAvailable=" + formatAmount(usableAvailable),
                    true
            );
        }

        BigDecimal totalMarginBalance = nonNullOrZero(snapshot.totalMarginBalance());
        BigDecimal totalInitialMargin = nonNullOrZero(snapshot.totalInitialMargin());

        BigDecimal maxUtilizationPct = config.maxMarginUtilizationPct();
        if (maxUtilizationPct != null) {
            if (totalMarginBalance.signum() <= 0) {
                throw new OrderSizingException(
                        "Margin guard blocked entry: totalMarginBalance=" + formatAmount(totalMarginBalance)
                                + " is non-positive",
                        true
                );
            }
            BigDecimal maxAccountIm = totalMarginBalance.multiply(maxUtilizationPct)
                    .divide(HUNDRED, 12, RoundingMode.HALF_UP);
            BigDecimal projectedIm = totalInitialMargin.add(requiredIm);
            if (projectedIm.compareTo(maxAccountIm) > 0) {
                throw new OrderSizingException(
                        "Margin guard blocked entry: projectedIM=" + formatAmount(projectedIm)
                                + " exceeds account cap=" + formatAmount(maxAccountIm),
                        true
                );
            }
        }

        BigDecimal botSharePct = config.effectiveMaxMarginSharePct();
        if (botSharePct.compareTo(HUNDRED) < 0) {
            if (totalMarginBalance.signum() <= 0) {
                throw new OrderSizingException(
                        "Margin guard blocked entry: totalMarginBalance=" + formatAmount(totalMarginBalance)
                                + " is non-positive",
                        true
                );
            }
            BigDecimal maxBotIm = totalMarginBalance.multiply(botSharePct)
                    .divide(HUNDRED, 12, RoundingMode.HALF_UP);
            if (requiredIm.compareTo(maxBotIm) > 0) {
                throw new OrderSizingException(
                        "Margin guard blocked entry: requiredIM=" + formatAmount(requiredIm)
                                + " exceeds bot share cap=" + formatAmount(maxBotIm),
                        true
                );
            }
        }
    }

    private static String formatAmount(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static BigDecimal nonNullOrZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
