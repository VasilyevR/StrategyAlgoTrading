package rv.trading.strategy.engine.core.port.execution;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;

@Configuration
public class BrokerExecutionFallbackConfiguration {

    @Bean
    @ConditionalOnMissingBean(BrokerExecutionPort.class)
    public BrokerExecutionPort brokerExecutionPort() {
        return new UnsupportedBrokerExecutionAdapter();
    }

    private static final class UnsupportedBrokerExecutionAdapter implements BrokerExecutionPort {

        @Override
        public BigDecimal getAvailableBalance(long brokerClientId, long instrumentPairId) {
            throw unsupported();
        }

        @Override
        public OrderExecutionReceipt placeOrder(PlaceOrderCommand command) {
            throw unsupported();
        }

        @Override
        public void amendStopLoss(AmendStopLossCommand command) {
            throw unsupported();
        }

        @Override
        public void cancelOrder(long brokerClientId, long instrumentPairId, String exchangeOrderId) {
            throw unsupported();
        }

        private UnsupportedOperationException unsupported() {
            return new UnsupportedOperationException("BrokerExecutionPort adapter is not configured");
        }
    }
}
