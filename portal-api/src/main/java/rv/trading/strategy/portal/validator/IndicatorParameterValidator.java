package rv.trading.strategy.portal.validator;

import org.springframework.stereotype.Component;
import rv.trading.strategy.portal.dto.view.IndicatorParameterView;

import java.util.List;

@Component
public class IndicatorParameterValidator {
    public void validateAllowedValue(IndicatorParameterView parameter, String value) {
        List<String> allowedValues = parameter.allowedValues();
        if (allowedValues != null && !allowedValues.isEmpty() && !allowedValues.contains(value)) {
            throw new IllegalArgumentException("Value is not allowed for indicator parameter: " + parameter.paramKey());
        }
    }
}
