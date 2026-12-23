package rv.trading.strategy.engine.broker.bitfinex;

import java.util.Locale;

import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.PAPER_QUOTE_SUFFIX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.QUOTE_TESTUSD;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.QUOTE_USD;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.QUOTE_UST;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.SYMBOL_DELIMITER;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.TRADING_SYMBOL_PREFIX;

public final class BitfinexSymbolNormalizer {

    private BitfinexSymbolNormalizer() {
    }

    public static String toTradingSymbol(String symbol) {
        if (symbol == null) {
            return "";
        }
        String trimmed = symbol.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String normalized = stripLeadingPrefix(trimmed).toUpperCase(Locale.ROOT);
        return TRADING_SYMBOL_PREFIX + normalized;
    }

    public static String extractQuoteCurrency(String symbol) {
        if (symbol == null || symbol.isBlank()) {
            return QUOTE_USD;
        }
        String upper = stripLeadingPrefix(symbol.trim()).toUpperCase(Locale.ROOT);
        if (upper.contains(PAPER_QUOTE_SUFFIX)) {
            return QUOTE_TESTUSD;
        }
        int delimiterIndex = upper.lastIndexOf(SYMBOL_DELIMITER);
        if (delimiterIndex >= 0 && delimiterIndex < upper.length() - 1) {
            return upper.substring(delimiterIndex + 1);
        }
        if (upper.endsWith(QUOTE_UST)) {
            return QUOTE_UST;
        }
        if (upper.endsWith(QUOTE_USD)) {
            return QUOTE_USD;
        }
        return QUOTE_USD;
    }

    private static String stripLeadingPrefix(String trimmed) {
        if (trimmed.length() > 1 && trimmed.charAt(0) == 't') {
            return trimmed.substring(1);
        }
        return trimmed;
    }
}
