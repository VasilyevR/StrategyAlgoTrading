package rv.trading.strategy.engine.broker;

import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.engine.core.port.execution.AccountMarginSnapshot;
import rv.trading.strategy.engine.core.port.execution.AmendStopLossCommand;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import rv.trading.strategy.engine.core.port.execution.PlaceOrderCommand;

import java.math.BigDecimal;

public interface BrokerTradingAdapter {
    BrokerCode brokerCode();

    default java.util.Optional<OrderExecutionReceipt> fetchOrderReceipt(
            DecryptedBrokerCredentials credentials, String symbol, String exchangeOrderId) {
        return java.util.Optional.empty();
    }

    BigDecimal getAvailableBalance(DecryptedBrokerCredentials credentials,
                                   long instrumentPairId);

    default AccountMarginSnapshot getAccountMarginSnapshot(DecryptedBrokerCredentials credentials,
                                                           long instrumentPairId) {
        BigDecimal available = getAvailableBalance(credentials, instrumentPairId);
        BigDecimal normalized = available == null ? BigDecimal.ZERO : available;
        return new AccountMarginSnapshot(normalized, normalized, BigDecimal.ZERO);
    }

    OrderExecutionReceipt placeOrder(DecryptedBrokerCredentials credentials,
                                     PlaceOrderCommand command);

    void amendStopLoss(DecryptedBrokerCredentials credentials,
                       AmendStopLossCommand command);

    void cancelOrder(DecryptedBrokerCredentials credentials,
                     long instrumentPairId,
                     String exchangeOrderId);

    default void setLeverage(DecryptedBrokerCredentials credentials, String symbol, int leverage) {
    }
}
