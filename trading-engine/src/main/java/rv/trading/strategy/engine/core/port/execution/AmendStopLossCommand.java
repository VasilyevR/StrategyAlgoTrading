package rv.trading.strategy.engine.core.port.execution;

import java.math.BigDecimal;

public record AmendStopLossCommand(
        long brokerClientId,
        long instrumentPairId,
        String symbol,
        String exchangeOrderId,
        BigDecimal newStopPrice
) {
}
