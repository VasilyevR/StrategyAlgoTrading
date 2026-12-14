package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.portal.dto.request.BrokerRequest;
import rv.trading.strategy.portal.dto.view.BrokerView;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface BrokerMapper {

    BrokerView toView(BrokerEntity entity);

    @Mapping(target = "id", ignore = true)
    BrokerEntity toEntity(BrokerRequest request);

    @Mapping(target = "id", ignore = true)
    void updateEntity(BrokerRequest request, @MappingTarget BrokerEntity entity);
}
