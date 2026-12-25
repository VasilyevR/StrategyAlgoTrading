package rv.trading.strategy.collector.config;

import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class BacktestCacheProperties {

    private boolean enabled;

    @Positive
    private long ttlMinutes;
}
