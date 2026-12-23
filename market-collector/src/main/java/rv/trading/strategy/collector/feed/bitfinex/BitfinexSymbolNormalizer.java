package rv.trading.strategy.collector.feed.bitfinex;

import java.util.Locale;

public final class BitfinexSymbolNormalizer {

    private BitfinexSymbolNormalizer() {
    }

    public static String toTradingSymbol(String symbol) {
        return BitfinexConstants.TRADING_SYMBOL_PREFIX + toConfigPair(symbol);
    }

    public static String toConfigPair(String symbol) {
        if (symbol == null) {
            return "";
        }
        String trimmed = symbol.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String upper = trimmed.toUpperCase(Locale.ROOT);
        char first = trimmed.charAt(0);
        if (trimmed.length() > 1 && first == 't') {
            return upper.substring(1);
        }
        return upper;
    }
}
