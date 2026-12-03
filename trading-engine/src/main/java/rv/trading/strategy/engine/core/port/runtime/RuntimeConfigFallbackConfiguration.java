package rv.trading.strategy.engine.core.port.runtime;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.engine.config.TradingEngineProperties;

@Configuration
public class RuntimeConfigFallbackConfiguration {

    @Bean
    @ConditionalOnMissingBean(RuntimeConfigPort.class)
    public RuntimeConfigPort runtimeConfigPort(
            TradingEngineProperties properties,
            @Qualifier("portalApiRestClient") ObjectProvider<RestClient> portalApiRestClientProvider) {
        PortalWorkerStatusReporter statusReporter = new PortalWorkerStatusReporter(portalApiRestClientProvider);
        return new ConfiguredRuntimeConfigAdapter(properties, statusReporter);
    }
}
