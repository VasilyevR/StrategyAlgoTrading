package rv.trading.strategy.portal.client.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.portal.client.MarketCollectorClient;

import java.time.Duration;

@Configuration
public class MarketCollectorClientConfiguration {

    @Bean
    MarketCollectorClient marketCollectorClient(
            @Qualifier("marketCollectorRestClient") RestClient restClient
    ) {
        HttpServiceProxyFactory factory = HttpServiceProxyFactory
                .builderFor(RestClientAdapter.create(restClient))
                .build();
        return factory.createClient(MarketCollectorClient.class);
    }

    @Bean("marketCollectorRestClient")
    RestClient marketCollectorRestClient(
            @Value("${services.market-collector.url}") String baseUrl,
            @Value("${services.internal-token}") String token
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl(baseUrl)
                .defaultHeader(InternalApiHeaders.INTERNAL_TOKEN, token)
                .build();
    }
}
