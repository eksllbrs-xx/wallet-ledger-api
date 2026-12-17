package io.github.eksllbrsxx.ledger.support;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** A small HTTP client for tests, so they read as user stories. Never throws on 4xx/5xx: tests check the status. */
public final class TestApi {

    public static final String ADMIN_EMAIL = "admin@ledger.test";
    public static final String ADMIN_PASSWORD = "admin-password-for-tests";
    public static final String PASSWORD = "correct-horse-battery";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final RestClient http;
    private final String token;

    public TestApi(int port) {
        this(RestClient.builder().baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (request, response) -> { })
                .build(), null);
    }

    private TestApi(RestClient http, String token) {
        this.http = http;
        this.token = token;
    }

    public record Response(int status, HttpHeaders headers, String body) {
        public JsonNode json() {
            return JSON.readTree(body == null || body.isEmpty() ? "null" : body);
        }

        public String text(String field) {
            return json().path(field).asString();
        }
    }

    public TestApi as(String accessToken) {
        return new TestApi(http, accessToken);
    }

    public Response get(String path) {
        return send(http.get().uri(path));
    }

    public Response post(String path, Object body) {
        return send(http.post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body));
    }

    private Response send(RestClient.RequestHeadersSpec<?> request) {
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }

        return request.exchange((req, res) -> new Response(res.getStatusCode().value(), res.getHeaders(),
                new String(res.getBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
    }

    public Response register(String email) {
        return post("/api/auth/register", Map.of("email", email, "password", PASSWORD, "fullName", "Test Customer"));
    }

    public Response login(String email, String password) {
        return post("/api/auth/login", Map.of("email", email, "password", password));
    }

    /** A new customer, signed in. */
    public TestApi newCustomer() {
        var email = "customer-" + UUID.randomUUID() + "@example.com";
        var registered = register(email);
        if (registered.status() != 201) {
            throw new IllegalStateException("register: " + registered);
        }

        return as(login(email, PASSWORD).text("accessToken"));
    }

    public TestApi admin() {
        return as(login(ADMIN_EMAIL, ADMIN_PASSWORD).text("accessToken"));
    }

    /** Opens a wallet and returns its id. */
    public String openWallet(String name) {
        var response = post("/api/wallets", Map.of("name", name));
        if (response.status() != 201) {
            throw new IllegalStateException("open wallet: " + response);
        }

        return response.text("id");
    }
}
