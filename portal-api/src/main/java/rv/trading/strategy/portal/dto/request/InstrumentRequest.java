package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import rv.trading.strategy.contracts.enums.InstrumentAssetType;

public record InstrumentRequest(@NotNull @Size(max = 32) String symbol,
                                @NotNull @Size(max = 128) String name,
                                @NotNull InstrumentAssetType assetType) {
}
