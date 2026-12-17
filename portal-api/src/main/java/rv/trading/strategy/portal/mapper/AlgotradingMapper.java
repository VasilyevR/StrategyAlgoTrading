package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.OrchestratorRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.portal.dto.request.AlgotradingParametersRequest;
import rv.trading.strategy.portal.dto.request.AlgotradingRequest;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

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
    @Mapping(target = "leverage", source = "leverage", defaultExpression = "java(1)")
    AlgotradingEntity toEntity(AlgotradingRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "errorMessage", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "archivedAt", ignore = true)
    @Mapping(target = "leverage", source = "leverage", defaultExpression = "java(1)")
    void updateEntity(AlgotradingRequest request, @MappingTarget AlgotradingEntity entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "brokerClientId", ignore = true)
    @Mapping(target = "strategyId", ignore = true)
    @Mapping(target = "instrumentPairId", ignore = true)
    @Mapping(target = "timeframeId", ignore = true)
    @Mapping(target = "directionMode", ignore = true)
    @Mapping(target = "sizingMode", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "errorMessage", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "archivedAt", ignore = true)
    @Mapping(target = "leverage", source = "leverage", defaultExpression = "java(1)")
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
    AlgotradingRuntimeConfig toRuntimeConfig(AlgotradingEntity entity, InstrumentPairEntity pair,
                                             TimeframeEntity timeframe, StrategyEntity strategy,
                                             List<StrategyIndicatorConfig> indicators,
                                             OrchestratorRuntimeConfig orchestrator);
}
