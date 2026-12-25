package rv.trading.strategy.collector.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;
import rv.trading.strategy.contracts.dto.internal.MarketSubscription;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.ArrayList;
import java.util.List;

@Setter
@Getter
@Component
@Validated
@ConfigurationProperties(prefix = "market-collector")
public class MarketCollectorProperties {

    @NotBlank
    private String bybitRestBaseUrl;

    @NotBlank
    private String bybitWebSocketBaseUrl;

    @NotBlank
    private String bitfinexRestBaseUrl;

    @NotBlank
    private String bitfinexWebSocketBaseUrl;

    @Positive
    private int backfillLimit;

    @Positive
    private int heartbeatIntervalSeconds;

    @Positive
    private long reconnectInitialDelayMillis;

    @Positive
    private long reconnectMaxDelayMillis;

    @Valid
    @NotNull
    private BacktestCacheProperties backtestCache = new BacktestCacheProperties();

    private List<MarketSubscription> subscriptions = new ArrayList<>();
}
