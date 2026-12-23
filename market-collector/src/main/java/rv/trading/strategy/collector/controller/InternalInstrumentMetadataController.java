package rv.trading.strategy.collector.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rv.trading.strategy.collector.feed.bitfinex.BitfinexInstrumentInfoClient;
import rv.trading.strategy.collector.feed.bybit.BybitInstrumentInfoClient;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.InstrumentSpecView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;

@RestController
public class InternalInstrumentMetadataController {

    private final BybitInstrumentInfoClient bybitInstrumentInfoClient;

    private final BitfinexInstrumentInfoClient bitfinexInstrumentInfoClient;

    public InternalInstrumentMetadataController(BybitInstrumentInfoClient bybitInstrumentInfoClient,
                                                BitfinexInstrumentInfoClient bitfinexInstrumentInfoClient) {
        this.bybitInstrumentInfoClient = bybitInstrumentInfoClient;
        this.bitfinexInstrumentInfoClient = bitfinexInstrumentInfoClient;
    }

    @GetMapping(InternalApiPaths.INSTRUMENT_METADATA)
    public ResponseEntity<InstrumentSpecView> getInstrumentMetadata(
            @RequestParam(InternalApiParams.BROKER_CODE_PARAM) BrokerCode brokerCode,
            @RequestParam(InternalApiParams.SYMBOL_PARAM) String symbol,
            @RequestParam(InternalApiParams.MARKET_TYPE_PARAM) InstrumentMarketType marketType
    ) {
        if (brokerCode == BrokerCode.BYBIT) {
            return bybitInstrumentInfoClient.fetchInstrumentSpec(symbol, marketType)
                    .map(ResponseEntity::ok)
                    .orElseGet(() -> ResponseEntity.notFound().build());
        }
        if (brokerCode == BrokerCode.BITFINEX) {
            return bitfinexInstrumentInfoClient.fetchInstrumentSpec(symbol, marketType)
                    .map(ResponseEntity::ok)
                    .orElseGet(() -> ResponseEntity.notFound().build());
        }
        return ResponseEntity.notFound().build();
    }
}
