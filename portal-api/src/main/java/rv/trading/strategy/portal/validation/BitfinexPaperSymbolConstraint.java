package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Locale;
import java.util.Optional;

public class BitfinexPaperSymbolConstraint implements BusinessConstraint<BitfinexPaperSymbolContext> {

    private static final String TEST_PREFIX = "TEST";

    private static final String TEST_QUOTE_MARKER = ":TEST";

    @Override
    public Optional<BusinessViolation> validate(BitfinexPaperSymbolContext context) {
        if (context.brokerCode() != BrokerCode.BITFINEX || context.symbol() == null) {
            return Optional.empty();
        }
        if (context.paper() != isTestSymbol(context.symbol())) {
            return BusinessValidationChain.violation(PortalBusinessError.BITFINEX_PAPER_SYMBOL_MISMATCH);
        }
        return Optional.empty();
    }

    private static boolean isTestSymbol(String symbol) {
        String normalized = stripLeadingTypePrefix(symbol).toUpperCase(Locale.ROOT);
        return normalized.startsWith(TEST_PREFIX) || normalized.contains(TEST_QUOTE_MARKER);
    }

    private static String stripLeadingTypePrefix(String symbol) {
        if (!symbol.isEmpty() && (symbol.charAt(0) == 't' || symbol.charAt(0) == 'T')) {
            return symbol.substring(1);
        }
        return symbol;
    }
}
