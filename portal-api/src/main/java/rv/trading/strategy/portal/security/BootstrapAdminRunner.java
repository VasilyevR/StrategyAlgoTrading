package rv.trading.strategy.portal.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BootstrapAdminRunner {
    @Bean
    ApplicationRunner bootstrapAdmin(BootstrapAdminService bootstrapAdminService,
                                     @Value("${portal.bootstrap-admin.login:}") String login,
                                     @Value("${portal.bootstrap-admin.password:}") String password) {
        return args -> bootstrapAdminService.createIfConfigured(login, password);
    }
}
