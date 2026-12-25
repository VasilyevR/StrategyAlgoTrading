package rv.trading.strategy.engine.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.engine.broker.BrokerClientEntry;
import rv.trading.strategy.engine.broker.bitfinex.BitfinexRequestSettings;
import rv.trading.strategy.engine.broker.bybit.BybitRequestSettings;

import java.util.ArrayList;
import java.util.List;

@Setter
@Getter
@Component
@Validated
@ConfigurationProperties(prefix = "trading-engine")
public class TradingEngineProperties {
    @NotBlank
    private String bybitLiveBaseUrl;
    @NotBlank
    private String bybitDemoBaseUrl;
    @Positive
    private long bybitRecvWindowMillis;
    @Positive
    private long bybitConnectTimeoutMillis = BybitRequestSettings.DEFAULT_CONNECT_TIMEOUT_MILLIS;
    @Positive
    private long bybitReadTimeoutMillis = BybitRequestSettings.DEFAULT_READ_TIMEOUT_MILLIS;
    @NotBlank
    private String bitfinexBaseUrl = BitfinexRequestSettings.DEFAULT_BASE_URL;
    @Positive
    private long bitfinexConnectTimeoutMillis = BitfinexRequestSettings.DEFAULT_CONNECT_TIMEOUT_MILLIS;
    @Positive
    private long bitfinexReadTimeoutMillis = BitfinexRequestSettings.DEFAULT_READ_TIMEOUT_MILLIS;
    private String masterEncryptionKey;
    private List<BrokerClientEntry> brokerClients = new ArrayList<>();
    private List<AlgotradingRuntimeConfig> algotradings = new ArrayList<>();

    @Valid
    @NotNull
    private BacktestCacheProperties backtestCache = new BacktestCacheProperties();

}
