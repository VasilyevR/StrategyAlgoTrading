package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;

@NoRepositoryBean
public interface PortalRepository<T, ID> extends JpaRepository<T, ID> {

    default String resourceName() {
        return "Resource";
    }

    default T getRequiredById(ID id) {
        return findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(resourceName() + " not found"));
    }
}
