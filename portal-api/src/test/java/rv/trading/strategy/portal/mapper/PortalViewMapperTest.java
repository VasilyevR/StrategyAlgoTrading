package rv.trading.strategy.portal.mapper;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import rv.trading.strategy.portal.dto.request.IndicatorParameterRequest;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;

import static org.assertj.core.api.Assertions.assertThat;

class PortalViewMapperTest {
    private final PortalViewMapper mapper = Mappers.getMapper(PortalViewMapper.class);

    @Test
    void parsesAllowedValuesFromCommaSeparatedRequest() {
        IndicatorParameterRequest request = Instancio.of(IndicatorParameterRequest.class)
                .set(Select.field(IndicatorParameterRequest.class, "allowedValues"), " CROSS, , THRESHOLD, ")
                .create();

        IndicatorParameterEntity entity = mapper.toIndicatorParameterEntity(request);

        assertThat(entity.getAllowedValues()).containsExactly("CROSS", "THRESHOLD");
    }
}
