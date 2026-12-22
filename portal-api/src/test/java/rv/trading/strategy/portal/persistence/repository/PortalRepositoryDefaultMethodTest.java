package rv.trading.strategy.portal.persistence.repository;

import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

class PortalRepositoryDefaultMethodTest {

    @Test
    void getRequiredByIdReturnsEntityWhenPresent() {
        StrategyRepository repository = Mockito.mock(StrategyRepository.class, Mockito.CALLS_REAL_METHODS);
        StrategyEntity entity = Instancio.create(StrategyEntity.class);
        when(repository.findById(42L)).thenReturn(Optional.of(entity));

        assertThat(repository.getRequiredById(42L)).isSameAs(entity);
    }

    @Test
    void getRequiredByIdThrowsResourceNotFoundWithRepositoryResourceName() {
        StrategyRepository repository = Mockito.mock(StrategyRepository.class, Mockito.CALLS_REAL_METHODS);
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> repository.getRequiredById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Strategy not found");
    }
}
