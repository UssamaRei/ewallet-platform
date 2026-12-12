package ma.ewallet.account.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Every API call needs a valid Keycloak access token. Who may do what (the URL rules) is here;
 * which accounts a user may touch (ownership) is checked in the service layer.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**", "/v3/api-docs/**",
                                "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        // Only transfer-service, with its own service-account token.
                        .requestMatchers("/internal/**").hasRole(KeycloakRoles.TRANSFER_POSTER)
                        // A user can freeze their own account, but only the back office can unfreeze it.
                        .requestMatchers(HttpMethod.POST, "/api/v1/accounts/*/activate").hasRole(KeycloakRoles.ADMIN)
                        .requestMatchers("/api/**").hasRole(KeycloakRoles.USER)
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(KeycloakRoles.authenticationConverter())))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF attacks ride on cookies; this API only accepts bearer tokens, so it is not exposed.
                .csrf(AbstractHttpConfigurer::disable);
        return http.build();
    }
}
