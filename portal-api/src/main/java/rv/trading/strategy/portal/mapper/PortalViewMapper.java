package rv.trading.strategy.portal.mapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.util.MultiValueMap;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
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
import rv.trading.strategy.portal.dto.request.StrategyRequest;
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
import rv.trading.strategy.portal.service.IndicatorParameterService;
import rv.trading.strategy.portal.validator.IndicatorParameterValidator;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static rv.trading.strategy.portal.mapper.PortalFormConstants.ALLOWED_VALUES_DELIMITER;
import static rv.trading.strategy.portal.mapper.PortalFormConstants.PARAMETER_PREFIX;
import static rv.trading.strategy.portal.mapper.PortalFormConstants.PARAMETER_ROW_DELIMITER;

@Mapper
public abstract class PortalViewMapper {
    @Autowired
    @Lazy
    protected IndicatorParameterService parameterService;

    @Autowired
    protected IndicatorParameterValidator parameterValidator;

    public abstract BrokerView toBrokerView(BrokerEntity entity);

    @Mapping(target = "id", ignore = true)
    public abstract BrokerEntity toBrokerEntity(BrokerRequest request);

    @Mapping(target = "id", ignore = true)
    public abstract void updateBroker(BrokerRequest request, @MappingTarget BrokerEntity entity);

    public abstract InstrumentView toInstrumentView(InstrumentEntity entity);

    @Mapping(target = "id", ignore = true)
    public abstract InstrumentEntity toInstrumentEntity(InstrumentRequest request);

    @Mapping(target = "id", ignore = true)
    public abstract void updateInstrument(InstrumentRequest request, @MappingTarget InstrumentEntity entity);

    public abstract InstrumentPairView toInstrumentPairView(InstrumentPairEntity entity);

    @Mapping(target = "id", ignore = true)
    public abstract InstrumentPairEntity toInstrumentPairEntity(InstrumentPairRequest request);

    @Mapping(target = "id", ignore = true)
    public abstract void updateInstrumentPair(InstrumentPairRequest request, @MappingTarget InstrumentPairEntity entity);

    public abstract TimeframeView toTimeframeView(TimeframeEntity entity);

    @Mapping(target = "id", ignore = true)
    public abstract TimeframeEntity toTimeframeEntity(TimeframeRequest request);

    @Mapping(target = "id", ignore = true)
    public abstract void updateTimeframe(TimeframeRequest request, @MappingTarget TimeframeEntity entity);

    public abstract IndicatorView toIndicatorView(IndicatorEntity entity);

    @Mapping(target = "id", ignore = true)
    public abstract IndicatorEntity toIndicatorEntity(IndicatorRequest request);

    @Mapping(target = "id", ignore = true)
    public abstract void updateIndicator(IndicatorRequest request, @MappingTarget IndicatorEntity entity);

    public abstract IndicatorParameterView toIndicatorParameterView(IndicatorParameterEntity entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "allowedValues", source = "allowedValues", qualifiedByName = "parseAllowedValues")
    public abstract IndicatorParameterEntity toIndicatorParameterEntity(IndicatorParameterRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "allowedValues", source = "allowedValues", qualifiedByName = "parseAllowedValues")
    public abstract void updateIndicatorParameter(IndicatorParameterRequest request,
                                                  @MappingTarget IndicatorParameterEntity entity);

    @Named("parseAllowedValues")
    protected List<String> parseAllowedValues(String allowedValues) {
        if (allowedValues == null) {
            return null;
        }
        List<String> values = Arrays.stream(allowedValues.split(ALLOWED_VALUES_DELIMITER))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
        return values.isEmpty() ? null : values;
    }

    @Mapping(target = "brokerCode", source = "brokerCode")
    @Mapping(target = "apiKeySuffix", source = "keySuffix")
    @Mapping(target = "apiSecretSuffix", source = "secretSuffix")
    public abstract BrokerClientView toBrokerClientView(BrokerClientEntity entity,
                                                        BrokerCode brokerCode,
                                                        String keySuffix, String secretSuffix);

    @Mapping(target = "ownerId", source = "entity.userId")
    @Mapping(target = "editable", source = "editable")
    @Mapping(target = "copyAllowed", source = "copyAllowed")
    @Mapping(target = "indicators", ignore = true)
    public abstract StrategyView toStrategyView(StrategyEntity entity, boolean editable, boolean copyAllowed);

    @Mapping(target = "algotradingId", source = "entity.id")
    @Mapping(target = "brokerClientId", source = "entity.brokerClientId")
    @Mapping(target = "instrumentPairId", source = "entity.instrumentPairId")
    @Mapping(target = "symbol", source = "pair.symbol")
    @Mapping(target = "timeframeCode", source = "timeframe.code")
    @Mapping(target = "indicators", source = "indicators")
    @Mapping(target = "minOrderQty", source = "pair.minOrderQty")
    @Mapping(target = "maxOrderQty", source = "pair.maxOrderQty")
    @Mapping(target = "minNotionalValue", source = "pair.minNotionalValue")
    public abstract AlgotradingRuntimeConfig toRuntimeConfig(AlgotradingEntity entity, InstrumentPairEntity pair,
                                                             TimeframeEntity timeframe, StrategyEntity strategy,
                                                             List<StrategyIndicatorConfig> indicators);

    @Mapping(target = "indicatorCode", source = "indicator.code")
    @Mapping(target = "alias", source = "entity.alias")
    @Mapping(target = "role", source = "entity.role")
    @Mapping(target = "conditionGroup", source = "entity.conditionGroup")
    @Mapping(target = "params", source = "entity.params")
    public abstract StrategyIndicatorConfig toStrategyIndicatorConfig(StrategyIndicatorEntity entity,
                                                                      IndicatorEntity indicator);

    public abstract AlgotradingView toAlgotradingView(AlgotradingEntity entity);

    public StrategyRequest toStrategyRequest(String name, String description, ExitMode exitMode,
                                             List<Long> indicatorIds, List<String> aliases,
                                             List<IndicatorRole> roles, List<Integer> conditionGroups,
                                             MultiValueMap<String, String> form) {
        List<Long> ids = indicatorIds == null ? List.of() : indicatorIds;
        List<String> indicatorAliases = aliases == null ? List.of() : aliases;
        List<IndicatorRole> indicatorRoles = roles == null ? List.of() : roles;
        List<Integer> groups = conditionGroups == null ? List.of() : conditionGroups;
        if (ids.size() != indicatorAliases.size() || ids.size() != indicatorRoles.size()
                || ids.size() != groups.size()) {
            throw new IllegalArgumentException("Indicator form fields must have matching row counts");
        }
        List<StrategyRequest.IndicatorRequest> definitions = new ArrayList<>();
        for (int row = 0; row < ids.size(); row++) {
            definitions.add(new StrategyRequest.IndicatorRequest(ids.get(row), indicatorAliases.get(row),
                    indicatorRoles.get(row), groups.get(row), parameters(row, ids.get(row), form)));
        }
        return new StrategyRequest(name, description, exitMode, definitions);
    }

    private Map<String, Object> parameters(int row, long indicatorId, MultiValueMap<String, String> form) {
        Map<String, IndicatorParameterView> parameters = new LinkedHashMap<>();
        for (IndicatorParameterView parameter : parameterService.listForIndicator(indicatorId)) {
            parameters.put(parameter.paramKey(), parameter);
        }
        Map<String, Object> values = new LinkedHashMap<>();
        String prefix = PARAMETER_PREFIX + row + PARAMETER_ROW_DELIMITER;
        form.forEach((key, entries) -> {
            if (key.startsWith(prefix) && !entries.isEmpty()) {
                String parameterName = key.substring(prefix.length());
                IndicatorParameterView parameter = parameters.get(parameterName);
                if (parameter == null) {
                    throw new IllegalArgumentException("Unknown indicator parameter");
                }
                values.put(parameterName, parseValue(parameter, entries.getFirst()));
            }
        });
        return values;
    }

    private Object parseValue(IndicatorParameterView parameter, String value) {
        parameterValidator.validateAllowedValue(parameter, value);
        return switch (parameter.dataType()) {
            case INT -> Integer.valueOf(value);
            case DECIMAL -> new BigDecimal(value);
            case BOOLEAN -> Boolean.valueOf(value);
            case STRING -> value;
        };
    }
}
