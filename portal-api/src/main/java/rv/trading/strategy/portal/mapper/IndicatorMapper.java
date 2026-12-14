package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.portal.dto.request.IndicatorRequest;
import rv.trading.strategy.portal.dto.view.IndicatorView;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface IndicatorMapper {

    IndicatorView toView(IndicatorEntity entity);

    @Mapping(target = "id", ignore = true)
    IndicatorEntity toEntity(IndicatorRequest request);

    @Mapping(target = "id", ignore = true)
    void updateEntity(IndicatorRequest request, @MappingTarget IndicatorEntity entity);
}
