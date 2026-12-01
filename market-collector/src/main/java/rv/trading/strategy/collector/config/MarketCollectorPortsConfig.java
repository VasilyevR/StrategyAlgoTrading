package rv.trading.strategy.collector.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.collector.feed.MarketSubscriptionPort;
import rv.trading.strategy.collector.feed.PropertiesMarketSubscriptionPort;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class MarketCollectorPortsConfig {

    @Bean
    @ConditionalOnMissingBean(MarketSubscriptionPort.class)
    public MarketSubscriptionPort marketSubscriptionPort(MarketCollectorProperties properties) {
        return new PropertiesMarketSubscriptionPort(properties);
    }

    @Bean
    public HttpClient marketDataHttpClient() {
        return HttpClient.newBuilder().build();
    }

    @Bean("portalApiRestClient")
    @ConditionalOnProperty(name = "services.portal-api.enabled", havingValue = "true")
    public RestClient portalApiRestClient(
            @Value("${services.portal-api.url}") String baseUrl,
            @Value("${services.internal-token}") String internalToken
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl(baseUrl)
                .defaultHeader(InternalApiHeaders.INTERNAL_TOKEN, internalToken)
                .build();
    }
}
