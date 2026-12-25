package br.com.gmontinny;

import br.com.gmontinny.infrastructure.config.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class SecurityConfigurationTests {

    @Test
    void noUserCanAuthenticateBeforeAuthenticationIsImplemented() {
        var config = new SecurityConfiguration();
        var users = config.userDetailsService();

        assertThrows(UsernameNotFoundException.class, () -> users.loadUserByUsername("any-user"));
    }
}
