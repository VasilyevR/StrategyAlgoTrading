package rv.trading.strategy.portal.validator;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import rv.trading.strategy.portal.dto.view.IndicatorParameterView;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IndicatorParameterValidatorTest {
    private final IndicatorParameterValidator validator = new IndicatorParameterValidator();

    @Test
    void acceptsConfiguredAllowedValue() {
        IndicatorParameterView parameter = parameterWithAllowedValues(List.of("CROSS", "THRESHOLD"));

        assertThatCode(() -> validator.validateAllowedValue(parameter, "THRESHOLD"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsValueOutsideConfiguredAllowedValues() {
        IndicatorParameterView parameter = parameterWithAllowedValues(List.of("CROSS", "THRESHOLD"));

        assertThatThrownBy(() -> validator.validateAllowedValue(parameter, "RANGE"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static IndicatorParameterView parameterWithAllowedValues(List<String> allowedValues) {
        return Instancio.of(IndicatorParameterView.class)
                .set(Select.field(IndicatorParameterView.class, "allowedValues"), allowedValues)
                .create();
    }
}
