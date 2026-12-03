package rv.trading.strategy.portal.security;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import rv.trading.strategy.portal.persistence.repository.UserRepository;

import java.util.List;

@Service
public class PortalUserDetailsService implements UserDetailsService {
    private final UserRepository userRepository;

    public PortalUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return userRepository.findByNormalizedLogin(username.trim())
                .map(user -> new PortalUserPrincipal(user.getId(), user.getLogin(), user.getPasswordHash(),
                        List.of(new SimpleGrantedAuthority(user.getRole().name())), user.isEnabled()))
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }
}
