package rv.trading.strategy.engine.core.port.execution;

import java.math.BigDecimal;
import java.util.Optional;

public interface BrokerExecutionPort {

    default Optional<OrderExecutionReceipt> fetchOrderReceipt(
            long brokerClientId, long instrumentPairId, String symbol, String exchangeOrderId) {
        return Optional.empty();
    }

    BigDecimal getAvailableBalance(long brokerClientId, long instrumentPairId);

    default AccountMarginSnapshot getAccountMarginSnapshot(long brokerClientId, long instrumentPairId) {
        BigDecimal available = getAvailableBalance(brokerClientId, instrumentPairId);
        BigDecimal normalized = available == null ? BigDecimal.ZERO : available;
        return new AccountMarginSnapshot(normalized, normalized, BigDecimal.ZERO);
    }

    OrderExecutionReceipt placeOrder(PlaceOrderCommand command);

    void amendStopLoss(AmendStopLossCommand command);

    void cancelOrder(long brokerClientId, long instrumentPairId, String exchangeOrderId);

    default void setLeverage(long brokerClientId, long instrumentPairId, String symbol, int leverage) {
    }
}
