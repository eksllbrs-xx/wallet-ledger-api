package io.github.eksllbrsxx.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.eksllbrsxx.ledger.support.IntegrationTest;
import io.github.eksllbrsxx.ledger.support.TestApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;

@IntegrationTest
class HealthIntegrationTest {

    @LocalServerPort
    int port;

    TestApi api;

    @BeforeEach
    void setUp() {
        api = new TestApi(port);
    }

    @Test
    void readiness_checks_the_database_and_reports_up_without_signing_in() {
        var response = api.get("/actuator/health/readiness");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"UP\"");
    }

    @Test
    void an_unknown_route_is_a_problem_details_404_once_signed_in() {
        var anonymous = api.get("/api/nothing-here");
        var signedIn = api.newCustomer().get("/api/nothing-here");

        assertThat(anonymous.status()).isEqualTo(401); // nothing about the API is revealed before signing in
        assertThat(signedIn.status()).isEqualTo(404);
        assertThat(signedIn.headers().getContentType()).hasToString("application/problem+json");
    }

    @Test
    void the_openapi_document_and_swagger_ui_are_public() {
        var document = api.get("/v3/api-docs");

        assertThat(document.status()).isEqualTo(200);
        assertThat(document.body()).contains("\"openapi\"", "/api/wallets");
        assertThat(api.get("/swagger-ui/index.html").status()).isEqualTo(200);
    }
}
