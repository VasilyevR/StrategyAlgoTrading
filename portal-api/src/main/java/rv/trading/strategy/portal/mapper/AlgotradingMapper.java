package rv.trading.strategy.portal.mapper;

import org.mapstruct.*;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.MarketSubscription;
import rv.trading.strategy.contracts.dto.internal.OrchestratorRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.dto.request.AlgotradingParametersRequest;
import rv.trading.strategy.portal.dto.request.AlgotradingRequest;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

import java.math.BigDecimal;
import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface AlgotradingMapper {

    AlgotradingView toView(AlgotradingEntity entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "errorMessage", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "archivedAt", ignore = true)
    @Mapping(target = "leverage", source = "leverage", defaultValue = "1")
    @Mapping(target = "maxMarginSharePct", source = "maxMarginSharePct", qualifiedByName = "toMaxMarginSharePct")
    AlgotradingEntity toEntity(AlgotradingRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "errorMessage", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "archivedAt", ignore = true)
    @Mapping(target = "leverage", source = "leverage", defaultValue = "1")
    @Mapping(target = "maxMarginSharePct", source = "maxMarginSharePct", qualifiedByName = "toMaxMarginSharePct")
    void updateEntity(AlgotradingRequest request, @MappingTarget AlgotradingEntity entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "brokerClientId", ignore = true)
    @Mapping(target = "strategyId", ignore = true)
    @Mapping(target = "instrumentPairId", ignore = true)
    @Mapping(target = "timeframeId",
            nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "directionMode", ignore = true)
    @Mapping(target = "sizingMode",
            nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "errorMessage", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "archivedAt", ignore = true)
    @Mapping(target = "leverage", source = "leverage", defaultValue = "1")
    @Mapping(target = "maxMarginSharePct",
            nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateParameters(AlgotradingParametersRequest request, @MappingTarget AlgotradingEntity entity);

    @Mapping(target = "algotradingId", source = "entity.id")
    @Mapping(target = "brokerClientId", source = "entity.brokerClientId")
    @Mapping(target = "instrumentPairId", source = "entity.instrumentPairId")
    @Mapping(target = "symbol", source = "pair.symbol")
    @Mapping(target = "timeframeCode", source = "timeframe.code")
    @Mapping(target = "indicators", source = "indicators")
    @Mapping(target = "minOrderQty", source = "pair.minOrderQty")
    @Mapping(target = "maxOrderQty", source = "pair.maxOrderQty")
    @Mapping(target = "minNotionalValue", source = "pair.minNotionalValue")
    @Mapping(target = "orchestrator", source = "orchestrator")
    @Mapping(target = "maxMarginUtilizationPct", source = "brokerClient.maxMarginUtilizationPct")
    @Mapping(target = "maxMarginSharePct", source = "entity.maxMarginSharePct")
    AlgotradingRuntimeConfig toRuntimeConfig(AlgotradingEntity entity, InstrumentPairEntity pair,
                                             TimeframeEntity timeframe, StrategyEntity strategy,
                                             List<StrategyIndicatorConfig> indicators,
                                             OrchestratorRuntimeConfig orchestrator,
                                             BrokerClientEntity brokerClient);

    @Named("toMaxMarginSharePct")
    default BigDecimal toMaxMarginSharePct(BigDecimal maxMarginSharePct) {
        return maxMarginSharePct == null ? new BigDecimal("100.00") : maxMarginSharePct;
    }

    @Mapping(target = "instrumentPairId", source = "pair.id")
    @Mapping(target = "brokerCode", source = "broker.code")
    @Mapping(target = "symbol", source = "pair.symbol")
    @Mapping(target = "marketCategory", source = "pair.marketType", qualifiedByName = "toMarketCategory")
    @Mapping(target = "timeframes", source = "timeframes")
    MarketSubscription toMarketSubscription(InstrumentPairEntity pair,
                                            BrokerEntity broker,
                                            List<TimeframeCode> timeframes);

    @Named("toMarketCategory")
    default String toMarketCategory(InstrumentMarketType marketType) {
        return marketType == null ? null : marketType.marketCategory();
    }
}
