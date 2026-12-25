package rv.trading.strategy.portal.service;

import org.springframework.stereotype.Component;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.portal.dto.request.BotOrchestratorConditionRequest;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;
import rv.trading.strategy.portal.persistence.repository.IndicatorParameterRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
import rv.trading.strategy.portal.validation.PortalBusinessError;
import rv.trading.strategy.portal.validator.IndicatorParameterValidator;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class OrchestratorConditionSupport {

    private final IndicatorRepository indicatorRepository;

    private final IndicatorParameterRepository indicatorParameterRepository;

    private final IndicatorParameterValidator indicatorParameterValidator;

    public OrchestratorConditionSupport(IndicatorRepository indicatorRepository,
                                        IndicatorParameterRepository indicatorParameterRepository,
                                        IndicatorParameterValidator indicatorParameterValidator) {
        this.indicatorRepository = indicatorRepository;
        this.indicatorParameterRepository = indicatorParameterRepository;
        this.indicatorParameterValidator = indicatorParameterValidator;
    }

    public Map<Long, IndicatorEntity> resolveIndicators(List<BotOrchestratorConditionRequest> conditions) {
        if (conditions == null || conditions.isEmpty()) {
            return Map.of();
        }
        Set<Long> indicatorIds = new LinkedHashSet<>();
        for (BotOrchestratorConditionRequest condition : conditions) {
            if (condition.leftIndicatorId() != null) {
                indicatorIds.add(condition.leftIndicatorId());
            }
            if (condition.rightOperandType() == OrchestratorRightOperandType.INDICATOR_METRIC
                    && condition.rightIndicatorId() != null) {
                indicatorIds.add(condition.rightIndicatorId());
            }
        }
        if (indicatorIds.isEmpty()) {
            return Map.of();
        }
        return indicatorRepository.findAllById(indicatorIds).stream()
                .collect(Collectors.toMap(IndicatorEntity::getId, Function.identity()));
    }

    public Map<Long, Map<String, IndicatorParameterEntity>> loadParametersByIndicator(Collection<Long> indicatorIds) {
        if (indicatorIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Map<String, IndicatorParameterEntity>> byIndicator = new LinkedHashMap<>();
        for (IndicatorParameterEntity parameter : indicatorParameterRepository.findByIndicatorIdIn(indicatorIds)) {
            byIndicator.computeIfAbsent(parameter.getIndicatorId(), ignored -> new LinkedHashMap<>())
                    .put(parameter.getParamKey(), parameter);
        }
        return byIndicator;
    }

    public Map<String, Object> parseIndicatorParams(Map<String, String> rawParams,
                                                    Map<String, IndicatorParameterEntity> parameterDefs) {
        if (rawParams == null || rawParams.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> parsed = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : rawParams.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (value == null || value.isBlank()) {
                continue;
            }
            IndicatorParameterEntity paramDef = parameterDefs.get(key);
            if (paramDef == null) {
                throw new BusinessValidationException(new BusinessViolation(
                        PortalBusinessError.UNKNOWN_INDICATOR_PARAMETER,
                        PortalBusinessError.UNKNOWN_INDICATOR_PARAMETER.messageTemplate().formatted(key)
                ));
            }
            parsed.put(key, indicatorParameterValidator.validateAndParse(paramDef, value));
        }
        return parsed;
    }

    public Map<String, String> toStringParams(Map<String, Object> rawParams) {
        if (rawParams == null || rawParams.isEmpty()) {
            return Map.of();
        }
        Map<String, String> converted = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : rawParams.entrySet()) {
            if (entry.getValue() != null) {
                converted.put(entry.getKey(), String.valueOf(entry.getValue()));
            }
        }
        return converted;
    }
}
