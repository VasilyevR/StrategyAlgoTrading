package rv.trading.strategy.portal.validator;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import rv.trading.strategy.contracts.enums.IndicatorParameterDataType;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.portal.dto.view.IndicatorParameterView;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;
import rv.trading.strategy.portal.validation.PortalBusinessError;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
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

    @Test
    void parsesValidTypedValuesFromEntity() {
        assertThat(validator.validateAndParse(entity(IndicatorParameterDataType.INT, null), "14"))
                .isEqualTo(14);
        assertThat(validator.validateAndParse(entity(IndicatorParameterDataType.DECIMAL, null), "1.75"))
                .isEqualTo(new BigDecimal("1.75"));
        assertThat(validator.validateAndParse(entity(IndicatorParameterDataType.BOOLEAN, null), "true"))
                .isEqualTo(true);
        assertThat(validator.validateAndParse(entity(IndicatorParameterDataType.STRING, List.of("EMA", "SMA")), "EMA"))
                .isEqualTo("EMA");
    }

    @Test
    void rejectsInvalidTypeOrDisallowedValueWithBusinessValidationException() {
        IndicatorParameterEntity intParam = entity(IndicatorParameterDataType.INT, null);
        assertThatThrownBy(() -> validator.validateAndParse(intParam, "abc"))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.INVALID_INDICATOR_PARAMETER_VALUE.code());

        IndicatorParameterEntity enumParam = entity(IndicatorParameterDataType.STRING, List.of("EMA", "SMA"));
        assertThatThrownBy(() -> validator.validateAndParse(enumParam, "WMA"))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.INVALID_INDICATOR_PARAMETER_VALUE.code());
    }

    private static IndicatorParameterView parameterWithAllowedValues(List<String> allowedValues) {
        return Instancio.of(IndicatorParameterView.class)
                .set(Select.field(IndicatorParameterView.class, "allowedValues"), allowedValues)
                .create();
    }

    private static IndicatorParameterEntity entity(IndicatorParameterDataType dataType, List<String> allowedValues) {
        return Instancio.of(IndicatorParameterEntity.class)
                .set(Select.field(IndicatorParameterEntity.class, "dataType"), dataType)
                .set(Select.field(IndicatorParameterEntity.class, "allowedValues"), allowedValues)
                .create();
    }
}
