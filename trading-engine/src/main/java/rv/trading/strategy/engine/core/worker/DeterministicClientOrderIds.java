package rv.trading.strategy.engine.core.worker;

import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.TimeframeCode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

final class DeterministicClientOrderIds {

    private static final String HASH_ALGORITHM = "SHA-256";
    private static final int CLIENT_ORDER_SUFFIX_LENGTH = 24;
    private static final String OPEN_PREFIX = "OPEN:";
    private static final String CLOSE_PREFIX = "CLOSE:";
    private static final String STOP_PREFIX = "STOP:";
    private static final String SEPARATOR = ":";

    private DeterministicClientOrderIds() {
    }

    static String openClientOrderId(long algotradingId,
                                      TimeframeCode timeframeCode,
                                      Instant barBeginTime,
                                      OrderSide side) {
        if (barBeginTime == null || timeframeCode == null || side == null) {
            return AlgotradingWorker.uniqueClientOrderId(AlgotradingWorker.MARKET_CLIENT_ORDER_PREFIX);
        }
        String seed = OPEN_PREFIX + algotradingId
                + SEPARATOR + timeframeCode.name()
                + SEPARATOR + barBeginTime.getEpochSecond()
                + SEPARATOR + side.name();
        return AlgotradingWorker.MARKET_CLIENT_ORDER_PREFIX + sha256Prefix24(seed);
    }

    static String closeClientOrderId(long algotradingId,
                                       Long positionId,
                                       OrderSide side) {
        if (positionId == null || side == null) {
            return AlgotradingWorker.uniqueClientOrderId(AlgotradingWorker.MARKET_CLIENT_ORDER_PREFIX);
        }
        String seed = CLOSE_PREFIX + algotradingId
                + SEPARATOR + positionId
                + SEPARATOR + side.name();
        return AlgotradingWorker.MARKET_CLIENT_ORDER_PREFIX + sha256Prefix24(seed);
    }

    static String stopClientOrderId(long algotradingId, Long positionId) {
        if (positionId == null) {
            return AlgotradingWorker.uniqueClientOrderId(AlgotradingWorker.STOP_CLIENT_ORDER_PREFIX);
        }
        String seed = STOP_PREFIX + algotradingId + SEPARATOR + positionId;
        return AlgotradingWorker.STOP_CLIENT_ORDER_PREFIX + sha256Prefix24(seed);
    }

    static String sha256Prefix24(String seed) {
        try {
            MessageDigest digest = MessageDigest.getInstance(HASH_ALGORITHM);
            byte[] hash = digest.digest(seed.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, CLIENT_ORDER_SUFFIX_LENGTH);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 algorithm not available", exception);
        }
    }
}
