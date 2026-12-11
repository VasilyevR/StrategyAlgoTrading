package rv.trading.strategy.portal.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import rv.trading.strategy.contracts.dto.internal.InstrumentSpecView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;
import rv.trading.strategy.portal.client.MarketCollectorClient;

import java.util.Optional;

@Slf4j
@Service
public class InstrumentMetadataService {
    private final MarketCollectorClient marketCollectorClient;

    public InstrumentMetadataService(MarketCollectorClient marketCollectorClient) {
        this.marketCollectorClient = marketCollectorClient;
    }

    public Optional<InstrumentSpecView> find(BrokerCode brokerCode, String symbol,
                                             InstrumentMarketType marketType) {
        try {
            return Optional.ofNullable(marketCollectorClient.getInstrumentMetadata(brokerCode, symbol, marketType));
        } catch (RestClientException exception) {
            log.warn("Could not retrieve instrument metadata for {} {} {}", brokerCode, symbol, marketType,
                    exception);
            return Optional.empty();
        }
    }
}
