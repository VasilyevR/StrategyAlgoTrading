package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.UserEntity;

import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, Long> {
    Optional<UserEntity> findByEmailIgnoreCase(String email);
}
