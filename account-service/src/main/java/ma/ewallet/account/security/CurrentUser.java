package ma.ewallet.account.security;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * The logged-in user, read from the access token.
 *
 * @param id the Keycloak user id ({@code sub} claim): stored as the account's ownerId
 */
public record CurrentUser(String id, String name, boolean admin) {

    public static CurrentUser from(Jwt jwt) {
        String name = jwt.getClaimAsString("name");
        if (name == null || name.isBlank()) {
            name = jwt.getClaimAsString("preferred_username");
        }
        return new CurrentUser(jwt.getSubject(), name, KeycloakRoles.of(jwt).contains(KeycloakRoles.ADMIN));
    }
}
