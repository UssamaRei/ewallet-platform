package ma.ewallet.transfer.security;

import org.springframework.security.oauth2.jwt.Jwt;

/** The logged-in user, read from the access token ({@code sub} is the Keycloak user id). */
public record CurrentUser(String id, boolean admin) {

    public static CurrentUser from(Jwt jwt) {
        return new CurrentUser(jwt.getSubject(), KeycloakRoles.of(jwt).contains(KeycloakRoles.ADMIN));
    }
}
