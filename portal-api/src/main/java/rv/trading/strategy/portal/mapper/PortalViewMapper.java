package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyIndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;
import rv.trading.strategy.portal.dto.request.BrokerRequest;
import rv.trading.strategy.portal.dto.request.IndicatorParameterRequest;
import rv.trading.strategy.portal.dto.request.IndicatorRequest;
import rv.trading.strategy.portal.dto.request.InstrumentPairRequest;
import rv.trading.strategy.portal.dto.request.InstrumentRequest;
import rv.trading.strategy.portal.dto.request.TimeframeRequest;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.dto.view.BrokerClientView;
import rv.trading.strategy.portal.dto.view.BrokerView;
import rv.trading.strategy.portal.dto.view.IndicatorParameterView;
import rv.trading.strategy.portal.dto.view.IndicatorView;
import rv.trading.strategy.portal.dto.view.InstrumentPairView;
import rv.trading.strategy.portal.dto.view.InstrumentView;
import rv.trading.strategy.portal.dto.view.StrategyView;
import rv.trading.strategy.portal.dto.view.TimeframeView;

import java.util.List;

@Mapper
public interface PortalViewMapper {
    BrokerView toBrokerView(BrokerEntity entity);

    @Mapping(target = "id", ignore = true)
    BrokerEntity toBrokerEntity(BrokerRequest request);

    @Mapping(target = "id", ignore = true)
    void updateBroker(BrokerRequest request, @MappingTarget BrokerEntity entity);

    InstrumentView toInstrumentView(InstrumentEntity entity);

    @Mapping(target = "id", ignore = true)
    InstrumentEntity toInstrumentEntity(InstrumentRequest request);

    @Mapping(target = "id", ignore = true)
    void updateInstrument(InstrumentRequest request, @MappingTarget InstrumentEntity entity);

    InstrumentPairView toInstrumentPairView(InstrumentPairEntity entity);

    @Mapping(target = "id", ignore = true)
    InstrumentPairEntity toInstrumentPairEntity(InstrumentPairRequest request);

    @Mapping(target = "id", ignore = true)
    void updateInstrumentPair(InstrumentPairRequest request, @MappingTarget InstrumentPairEntity entity);

    TimeframeView toTimeframeView(TimeframeEntity entity);

    @Mapping(target = "id", ignore = true)
    TimeframeEntity toTimeframeEntity(TimeframeRequest request);

    @Mapping(target = "id", ignore = true)
    void updateTimeframe(TimeframeRequest request, @MappingTarget TimeframeEntity entity);

    IndicatorView toIndicatorView(IndicatorEntity entity);

    @Mapping(target = "id", ignore = true)
    IndicatorEntity toIndicatorEntity(IndicatorRequest request);

    @Mapping(target = "id", ignore = true)
    void updateIndicator(IndicatorRequest request, @MappingTarget IndicatorEntity entity);

    IndicatorParameterView toIndicatorParameterView(IndicatorParameterEntity entity);

    @Mapping(target = "id", ignore = true)
    IndicatorParameterEntity toIndicatorParameterEntity(IndicatorParameterRequest request);

    @Mapping(target = "id", ignore = true)
    void updateIndicatorParameter(IndicatorParameterRequest request, @MappingTarget IndicatorParameterEntity entity);

    @Mapping(target = "brokerCode", source = "brokerCode")
    @Mapping(target = "apiKeySuffix", source = "keySuffix")
    @Mapping(target = "apiSecretSuffix", source = "secretSuffix")
    BrokerClientView toBrokerClientView(BrokerClientEntity entity,
                                        BrokerCode brokerCode,
                                        String keySuffix, String secretSuffix);

    @Mapping(target = "ownerId", source = "entity.userId")
    @Mapping(target = "editable", source = "editable")
    @Mapping(target = "copyAllowed", source = "copyAllowed")
    @Mapping(target = "indicators", ignore = true)
    StrategyView toStrategyView(StrategyEntity entity, boolean editable, boolean copyAllowed);

    @Mapping(target = "algotradingId", source = "entity.id")
    @Mapping(target = "brokerClientId", source = "entity.brokerClientId")
    @Mapping(target = "instrumentPairId", source = "entity.instrumentPairId")
    @Mapping(target = "symbol", source = "pair.symbol")
    @Mapping(target = "timeframeCode", source = "timeframe.code")
    @Mapping(target = "indicators", source = "indicators")
    AlgotradingRuntimeConfig toRuntimeConfig(AlgotradingEntity entity, InstrumentPairEntity pair,
                                             TimeframeEntity timeframe, StrategyEntity strategy,
                                             List<StrategyIndicatorConfig> indicators);

    @Mapping(target = "indicatorCode", source = "indicator.code")
    @Mapping(target = "alias", source = "entity.alias")
    @Mapping(target = "role", source = "entity.role")
    @Mapping(target = "conditionGroup", source = "entity.conditionGroup")
    @Mapping(target = "params", source = "entity.params")
    StrategyIndicatorConfig toStrategyIndicatorConfig(StrategyIndicatorEntity entity, IndicatorEntity indicator);

    AlgotradingView toAlgotradingView(AlgotradingEntity entity);
}
