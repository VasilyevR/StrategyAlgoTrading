package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.portal.dto.request.IndicatorParameterRequest;
import rv.trading.strategy.portal.dto.view.IndicatorParameterView;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;

import java.util.Arrays;
import java.util.List;

import static rv.trading.strategy.portal.mapper.PortalFormConstants.ALLOWED_VALUES_DELIMITER;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface IndicatorParameterMapper {

    IndicatorParameterView toView(IndicatorParameterEntity entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "allowedValues", source = "allowedValues", qualifiedByName = "parseAllowedValues")
    IndicatorParameterEntity toEntity(IndicatorParameterRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "allowedValues", source = "allowedValues", qualifiedByName = "parseAllowedValues")
    void updateEntity(IndicatorParameterRequest request, @MappingTarget IndicatorParameterEntity entity);

    @Named("parseAllowedValues")
    default List<String> parseAllowedValues(String allowedValues) {
        if (allowedValues == null) {
            return null;
        }
        List<String> values = Arrays.stream(allowedValues.split(ALLOWED_VALUES_DELIMITER))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
        return values.isEmpty() ? null : values;
    }
}
