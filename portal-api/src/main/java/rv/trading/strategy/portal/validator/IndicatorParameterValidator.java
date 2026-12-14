package rv.trading.strategy.portal.validator;

import org.springframework.stereotype.Component;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.portal.dto.view.IndicatorParameterView;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;
import rv.trading.strategy.portal.validation.PortalBusinessError;

import java.math.BigDecimal;
import java.util.List;

@Component
public class IndicatorParameterValidator {

    public void validateAllowedValue(IndicatorParameterView parameter, String value) {
        List<String> allowedValues = parameter.allowedValues();
        if (allowedValues != null && !allowedValues.isEmpty() && !allowedValues.contains(value)) {
            throw new IllegalArgumentException("Value is not allowed for indicator parameter: " + parameter.paramKey());
        }
    }

    public Object validateAndParse(IndicatorParameterEntity parameter, String value) {
        if (value == null) {
            throw invalidValue(parameter, null);
        }
        List<String> allowedValues = parameter.getAllowedValues();
        if (allowedValues != null && !allowedValues.isEmpty() && !allowedValues.contains(value)) {
            throw invalidValue(parameter, value);
        }
        return switch (parameter.getDataType()) {
            case INT -> parseInt(parameter, value);
            case DECIMAL -> parseDecimal(parameter, value);
            case BOOLEAN -> parseBoolean(parameter, value);
            case STRING -> value;
        };
    }

    private static Integer parseInt(IndicatorParameterEntity parameter, String value) {
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException exception) {
            throw invalidValue(parameter, value);
        }
    }

    private static BigDecimal parseDecimal(IndicatorParameterEntity parameter, String value) {
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw invalidValue(parameter, value);
        }
    }

    private static Boolean parseBoolean(IndicatorParameterEntity parameter, String value) {
        if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            throw invalidValue(parameter, value);
        }
        return Boolean.valueOf(value);
    }

    private static BusinessValidationException invalidValue(IndicatorParameterEntity parameter, String value) {
        return new BusinessValidationException(new BusinessViolation(
                PortalBusinessError.INVALID_INDICATOR_PARAMETER_VALUE,
                PortalBusinessError.INVALID_INDICATOR_PARAMETER_VALUE.messageTemplate()
                        .formatted(value, parameter.getParamKey())
        ));
    }
}
