package rv.trading.strategy.engine.core.port.history;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class MarketHistoryFallbackConfiguration {

    @Bean
    @ConditionalOnMissingBean(MarketHistoryPort.class)
    public MarketHistoryPort marketHistoryPort() {
        return (instrumentPairId, timeframeCode, limit) -> List.of();
    }
}
