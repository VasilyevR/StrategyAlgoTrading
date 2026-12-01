package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.InstrumentAssetType;

public record InstrumentView(long id, String symbol, String name, InstrumentAssetType assetType) {
}
