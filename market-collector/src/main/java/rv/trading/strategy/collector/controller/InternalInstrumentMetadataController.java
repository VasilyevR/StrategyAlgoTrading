package rv.trading.strategy.collector.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rv.trading.strategy.collector.feed.bybit.BybitInstrumentInfoClient;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.InstrumentSpecView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;

@RestController
public class InternalInstrumentMetadataController {

    private final BybitInstrumentInfoClient bybitInstrumentInfoClient;

    public InternalInstrumentMetadataController(BybitInstrumentInfoClient bybitInstrumentInfoClient) {
        this.bybitInstrumentInfoClient = bybitInstrumentInfoClient;
    }

    @GetMapping(InternalApiPaths.INSTRUMENT_METADATA)
    public ResponseEntity<InstrumentSpecView> getInstrumentMetadata(
            @RequestParam(InternalApiParams.BROKER_CODE_PARAM) BrokerCode brokerCode,
            @RequestParam(InternalApiParams.SYMBOL_PARAM) String symbol,
            @RequestParam(InternalApiParams.MARKET_TYPE_PARAM) InstrumentMarketType marketType
    ) {
        if (brokerCode != BrokerCode.BYBIT) {
            return ResponseEntity.notFound().build();
        }

        return bybitInstrumentInfoClient.fetchInstrumentSpec(symbol, marketType)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
