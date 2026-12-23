package rv.trading.strategy.engine.broker.bitfinex;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.API_PATH_PREFIX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.HMAC_SHA384_ALGORITHM;

public final class BitfinexSigner {

    private static final long MICROS_PER_SECOND = 1_000_000L;

    private static final long NANOS_PER_MICRO = 1_000L;

    private static final ConcurrentHashMap<String, AtomicLong> NONCES_BY_API_KEY = new ConcurrentHashMap<>();

    private BitfinexSigner() {
    }

    public static long nextNonce(String apiKey) {
        Instant now = Instant.now();
        long nowMicros = now.getEpochSecond() * MICROS_PER_SECOND + now.getNano() / NANOS_PER_MICRO;
        AtomicLong counter = NONCES_BY_API_KEY.computeIfAbsent(apiKey, key -> new AtomicLong(0L));
        return counter.updateAndGet(prev -> Math.max(prev + 1L, nowMicros));
    }

    public static String sign(String path, long nonce, String bodyJson, String apiSecret) {
        String normalizedBody = bodyJson == null ? "" : bodyJson;
        String signaturePayload = API_PATH_PREFIX + path + nonce + normalizedBody;
        return hmacSha384(signaturePayload, apiSecret);
    }

    public static String hmacSha384(String payload, String apiSecret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA384_ALGORITHM);
            mac.init(new SecretKeySpec(apiSecret.getBytes(StandardCharsets.UTF_8), HMAC_SHA384_ALGORITHM));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                hex.append(String.format("%02x", value & 0xff));
            }
            return hex.toString();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Failed to sign Bitfinex request", exception);
        }
    }
}
