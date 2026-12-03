package rv.trading.strategy.engine.core.port.credentials;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import rv.trading.strategy.engine.config.TradingEngineProperties;

@Configuration
public class BrokerCredentialsFallbackConfiguration {

    @Bean
    @ConditionalOnMissingBean(BrokerCredentialsPort.class)
    public BrokerCredentialsPort brokerCredentialsPort(TradingEngineProperties properties) {
        return new ConfiguredBrokerCredentialsAdapter(properties);
    }
}
