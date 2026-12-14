package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.portal.dto.request.StrategyRequest;
import rv.trading.strategy.portal.dto.view.StrategyView;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyIndicatorEntity;

import java.util.List;
import java.util.Map;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface StrategyMapper {

    @Mapping(target = "ownerId", source = "entity.userId")
    @Mapping(target = "editable", source = "editable")
    @Mapping(target = "copyAllowed", source = "copyAllowed")
    @Mapping(target = "indicators", ignore = true)
    StrategyView toView(StrategyEntity entity, boolean editable, boolean copyAllowed);

    @Mapping(target = "ownerId", source = "entity.userId")
    @Mapping(target = "editable", source = "editable")
    @Mapping(target = "copyAllowed", source = "copyAllowed")
    @Mapping(target = "indicators", source = "indicators")
    StrategyView toView(StrategyEntity entity, boolean editable, boolean copyAllowed,
                        List<StrategyView.IndicatorView> indicators);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    StrategyEntity toEntity(StrategyRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateEntity(StrategyRequest request, @MappingTarget StrategyEntity entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "strategyId", source = "strategyId")
    StrategyIndicatorEntity toIndicatorEntity(long strategyId, StrategyRequest.IndicatorRequest definition);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "strategyId", source = "strategyId")
    StrategyIndicatorEntity copyIndicatorEntity(long strategyId, StrategyIndicatorEntity source);

    @Mapping(target = "indicatorId", source = "entity.indicatorId")
    @Mapping(target = "indicatorCode", expression = "java(indicator.getCode().name())")
    @Mapping(target = "alias", source = "entity.alias")
    @Mapping(target = "role", source = "entity.role")
    @Mapping(target = "conditionGroup", source = "entity.conditionGroup")
    @Mapping(target = "params", source = "entity.params")
    StrategyView.IndicatorView toIndicatorView(StrategyIndicatorEntity entity, IndicatorEntity indicator);

    @Mapping(target = "indicatorCode", source = "indicator.code")
    @Mapping(target = "alias", source = "entity.alias")
    @Mapping(target = "role", source = "entity.role")
    @Mapping(target = "conditionGroup", source = "entity.conditionGroup")
    @Mapping(target = "params", source = "entity.params")
    StrategyIndicatorConfig toIndicatorConfig(StrategyIndicatorEntity entity, IndicatorEntity indicator);

    StrategyRequest.IndicatorRequest toIndicatorDefinition(long indicatorId, String alias, IndicatorRole role,
                                                            int conditionGroup, Map<String, Object> params);

    StrategyRequest toStrategyRequest(String name, String description, ExitMode exitMode,
                                      List<StrategyRequest.IndicatorRequest> indicators);
}
