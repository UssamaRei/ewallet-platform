package ma.ewallet.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** Runs the real gateway in front of a tiny fake backend that echoes what it received. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutingTest {

    private static final HttpServer backend = startBackend();
    private static final AtomicReference<String> lastAuthorization = new AtomicReference<>();

    @DynamicPropertySource
    static void routeToFakeBackend(DynamicPropertyRegistry registry) {
        String url = "http://localhost:" + backend.getAddress().getPort();
        registry.add("ACCOUNT_SERVICE_URL", () -> url);
        registry.add("TRANSFER_SERVICE_URL", () -> url);
        registry.add("NOTIFICATION_SERVICE_URL", () -> url);
    }

    @AfterAll
    static void stopBackend() {
        backend.stop(0);
    }

    // Stands in for Keycloak: "user-token" is valid, anything else is rejected.
    @MockBean
    private ReactiveJwtDecoder jwtDecoder;

    @Autowired
    private WebTestClient client;

    @BeforeEach
    void acceptUserToken() {
        Jwt jwt = Jwt.withTokenValue("user-token").header("alg", "RS256").subject("user-1").build();
        when(jwtDecoder.decode(anyString())).thenReturn(Mono.error(new BadJwtException("invalid token")));
        when(jwtDecoder.decode("user-token")).thenReturn(Mono.just(jwt));
    }

    @Test
    void requestWithoutTokenIsRejectedAtTheGateway() {
        client.get().uri("/api/v1/accounts").exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void invalidTokenIsRejectedAtTheGateway() {
        client.get().uri("/api/v1/accounts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer forged-token")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void routesPublicApisAndPassesTheTokenOn() {
        client.get().uri("/api/v1/transfers/123")
                .header(HttpHeaders.AUTHORIZATION, "Bearer user-token")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("backend saw /api/v1/transfers/123");
        assertThat(lastAuthorization.get()).isEqualTo("Bearer user-token");
    }

    @Test
    void internalApisAreNotReachableThroughTheGateway() {
        client.post().uri("/internal/v1/transfer-postings")
                .header(HttpHeaders.AUTHORIZATION, "Bearer user-token")
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void corsPreflightFromTheWebAppIsAllowed() {
        client.options().uri("/api/v1/accounts")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.POST.name())
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Idempotency-Key")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200");
    }

    @Test
    void corsFromAnUnknownOriginIsRefused() {
        client.options().uri("/api/v1/accounts")
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.POST.name())
                .exchange()
                .expectStatus().isForbidden();
    }

    private static HttpServer startBackend() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                lastAuthorization.set(exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION));
                byte[] body = ("backend saw " + exchange.getRequestURI().getPath()).getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
