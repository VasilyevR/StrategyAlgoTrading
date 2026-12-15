package rv.trading.strategy.portal.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.ForwardedHeaderFilter;
import rv.trading.strategy.contracts.InternalApiPaths;

@Configuration
@EnableMethodSecurity
@EnableWebSecurity
public class SecurityConfiguration {
    @Bean
    InternalTokenAuthFilter internalTokenAuthFilter(@Value("${services.internal-token}") String token) {
        return new InternalTokenAuthFilter(token);
    }

    @Bean
    FilterRegistrationBean<InternalTokenAuthFilter> internalTokenFilterRegistration(
            InternalTokenAuthFilter internalTokenAuthFilter) {
        FilterRegistrationBean<InternalTokenAuthFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(internalTokenAuthFilter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, InternalTokenAuthFilter internalTokenAuthFilter)
            throws Exception {
        return http
                .csrf(csrf -> csrf.ignoringRequestMatchers(InternalApiPaths.INTERNAL + "/**"))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/login", "/css/**", "/js/**", "/webjars/**").permitAll()
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers(InternalApiPaths.INTERNAL + "/**")
                        .hasAuthority(PortalSecurityAuthorities.ROLE_INTERNAL)
                        .requestMatchers("/admin/**").hasAuthority(PortalSecurityAuthorities.ROLE_ADMIN)
                        .anyRequest().authenticated())
                .formLogin(form -> form.loginPage("/login")
                        .defaultSuccessUrl("/dashboard", true)
                        .permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login?logout").permitAll())
                .addFilterBefore(internalTokenAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @SuppressWarnings("removal")
    ForwardedHeaderFilter forwardedHeaderFilter() {
        return new ForwardedHeaderFilter();
    }
}
