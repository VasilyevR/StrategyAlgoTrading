package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.portal.dto.request.TimeframeRequest;
import rv.trading.strategy.portal.dto.view.TimeframeView;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface TimeframeMapper {

    TimeframeView toView(TimeframeEntity entity);

    @Mapping(target = "id", ignore = true)
    TimeframeEntity toEntity(TimeframeRequest request);

    @Mapping(target = "id", ignore = true)
    void updateEntity(TimeframeRequest request, @MappingTarget TimeframeEntity entity);
}
