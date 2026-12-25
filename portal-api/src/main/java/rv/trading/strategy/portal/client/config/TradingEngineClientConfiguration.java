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
import rv.trading.strategy.portal.client.TradingEngineClient;

import java.time.Duration;


@Configuration
public class TradingEngineClientConfiguration {
    @Bean
    TradingEngineClient tradingEngineClient(
            @Qualifier("tradeEngineRestClient") RestClient restClient
    ) {
        HttpServiceProxyFactory factory = HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient)).build();
        return factory.createClient(TradingEngineClient.class);
    }

    @Bean("tradeEngineRestClient")
    RestClient tradeEngineRestClient(
            @Value("${services.trade-engine.url}") String baseUrl,
            @Value("${services.internal-token}") String token,
            @Value("${services.trade-engine.connect-timeout:PT3S}") Duration connectTimeout,
            @Value("${services.trade-engine.read-timeout:PT60S}") Duration readTimeout
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(requestFactory).baseUrl(baseUrl)
                .defaultHeader(InternalApiHeaders.INTERNAL_TOKEN, token).build();
    }
}
