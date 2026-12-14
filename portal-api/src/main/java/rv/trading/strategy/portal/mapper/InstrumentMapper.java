package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.portal.dto.request.InstrumentRequest;
import rv.trading.strategy.portal.dto.view.InstrumentView;
import rv.trading.strategy.portal.persistence.entity.InstrumentEntity;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface InstrumentMapper {

    InstrumentView toView(InstrumentEntity entity);

    @Mapping(target = "id", ignore = true)
    InstrumentEntity toEntity(InstrumentRequest request);

    @Mapping(target = "id", ignore = true)
    void updateEntity(InstrumentRequest request, @MappingTarget InstrumentEntity entity);
}
