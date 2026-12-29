package rv.trading.strategy.portal.mapper;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.dto.view.TimeframeView;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TimeframeMapperTest {
    private final TimeframeMapper mapper = Mappers.getMapper(TimeframeMapper.class);

    @Test
    void mapsCodesByIdAndSkipsMissingDuplicateReferences() {
        TimeframeView m1 = timeframe(12L, TimeframeCode.M1);
        TimeframeView duplicate = timeframe(12L, TimeframeCode.H1);
        TimeframeView missingCode = timeframe(13L, null);

        Map<Long, String> labels = mapper.toLabelsById(Arrays.asList(m1, null, duplicate, missingCode));

        assertThat(labels).containsExactly(Map.entry(12L, "M1"));
        assertThat(mapper.toLabelsById(List.of())).isEmpty();
        assertThat(mapper.toLabelsById(null)).isEmpty();
    }

    private static TimeframeView timeframe(long id, TimeframeCode code) {
        return Instancio.of(TimeframeView.class)
                .set(Select.field(TimeframeView.class, "id"), id)
                .set(Select.field(TimeframeView.class, "code"), code)
                .create();
    }
}
