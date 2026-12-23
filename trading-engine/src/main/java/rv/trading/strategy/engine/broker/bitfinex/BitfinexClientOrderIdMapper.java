package rv.trading.strategy.engine.broker.bitfinex;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public final class BitfinexClientOrderIdMapper {

    public static final long MAX_CID_MASK = (1L << 45) - 1L;

    private static final String SHA_256_ALGORITHM = "SHA-256";

    private BitfinexClientOrderIdMapper() {
    }

    public static long toCid(String clientOrderId) {
        byte[] digest = sha256(clientOrderId);
        long value = ByteBuffer.wrap(digest).getLong() & MAX_CID_MASK;
        return value == 0L ? 1L : value;
    }

    private static byte[] sha256(String value) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance(SHA_256_ALGORITHM);
            return messageDigest.digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", exception);
        }
    }
}
