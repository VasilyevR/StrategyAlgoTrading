package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rv.trading.strategy.portal.persistence.entity.UserEntity;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends PortalRepository<UserEntity, Long> {

    @Override
    default String resourceName() {
        return "User";
    }

    @Query("select u from UserEntity u where lower(trim(u.login)) = lower(trim(:login))")
    Optional<UserEntity> findByNormalizedLogin(@Param("login") String login);

    @Query("select case when count(u) > 0 then true else false end "
            + "from UserEntity u where lower(trim(u.login)) = lower(trim(:login))")
    boolean existsByNormalizedLogin(@Param("login") String login);

    List<UserEntity> findAllByOrderByIdAsc();
}
