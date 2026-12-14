package rv.trading.strategy.portal.mapper;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.contracts.dto.internal.InstrumentSpecView;
import rv.trading.strategy.portal.dto.request.InstrumentPairRequest;
import rv.trading.strategy.portal.dto.view.InstrumentPairView;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface InstrumentPairMapper {

    InstrumentPairView toView(InstrumentPairEntity entity);

    @Mapping(target = "id", ignore = true)
    InstrumentPairEntity toEntity(InstrumentPairRequest request);

    @Mapping(target = "id", ignore = true)
    void updateEntity(InstrumentPairRequest request, @MappingTarget InstrumentPairEntity entity);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "brokerId", ignore = true)
    @Mapping(target = "baseInstrumentId", ignore = true)
    @Mapping(target = "quoteInstrumentId", ignore = true)
    @Mapping(target = "symbol", ignore = true)
    @Mapping(target = "marketType", ignore = true)
    @Mapping(target = "externalContractId", ignore = true)
    @Mapping(target = "primaryExchange", ignore = true)
    @Mapping(target = "active", ignore = true)
    void updateFromSpec(InstrumentSpecView spec, @MappingTarget InstrumentPairEntity entity);
}
