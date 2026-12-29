package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.portal.dto.request.TimeframeRequest;
import rv.trading.strategy.portal.dto.view.TimeframeView;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface TimeframeMapper {

    TimeframeView toView(TimeframeEntity entity);

    default Map<Long, String> toLabelsById(Collection<TimeframeView> timeframes) {
        Map<Long, String> labels = new LinkedHashMap<>();
        if (timeframes == null) {
            return labels;
        }
        for (TimeframeView timeframe : timeframes) {
            if (timeframe != null && timeframe.code() != null) {
                labels.putIfAbsent(timeframe.id(), timeframe.code().name());
            }
        }
        return labels;
    }

    @Mapping(target = "id", ignore = true)
    TimeframeEntity toEntity(TimeframeRequest request);

    @Mapping(target = "id", ignore = true)
    void updateEntity(TimeframeRequest request, @MappingTarget TimeframeEntity entity);
}
