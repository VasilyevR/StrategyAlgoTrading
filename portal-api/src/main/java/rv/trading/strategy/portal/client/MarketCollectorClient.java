package rv.trading.strategy.portal.client;

import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.InstrumentSpecView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;

@HttpExchange
public interface MarketCollectorClient {

    @GetExchange(InternalApiPaths.INSTRUMENT_METADATA)
    InstrumentSpecView getInstrumentMetadata(
            @RequestParam(InternalApiParams.BROKER_CODE_PARAM) BrokerCode brokerCode,
            @RequestParam(InternalApiParams.SYMBOL_PARAM) String symbol,
            @RequestParam(InternalApiParams.MARKET_TYPE_PARAM) InstrumentMarketType marketType
    );
}
