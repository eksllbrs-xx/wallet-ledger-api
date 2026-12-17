package io.github.eksllbrsxx.ledger.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.eksllbrsxx.ledger.support.IntegrationTest;
import io.github.eksllbrsxx.ledger.support.TestApi;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class WalletIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    TestApi api;

    @BeforeEach
    void setUp() {
        api = new TestApi(port);
    }

    private static Map<String, String> reason(String text) {
        return Map.of("reason", text);
    }

    @Test
    void a_customer_opens_a_wallet_backed_by_its_own_ledger_account() {
        var customer = api.newCustomer();

        var opened = customer.post("/api/wallets", Map.of("name", "  Savings "));
        var id = opened.text("id");

        assertThat(opened.status()).isEqualTo(201);
        assertThat(opened.headers().getLocation()).hasToString("/api/wallets/" + id);
        assertThat(opened.text("name")).isEqualTo("Savings");
        assertThat(opened.text("balance")).isEqualTo("0.00");
        assertThat(opened.text("currency")).isEqualTo("PHP");
        assertThat(opened.text("status")).isEqualTo("ACTIVE");
        var account = jdbc.sql("SELECT a.code, a.kind, a.balance FROM wallets w JOIN accounts a ON a.id = w.account_id WHERE w.id = ?")
                .param(UUID.fromString(id)).query().singleRow();
        assertThat(account).containsEntry("code", "wallet:" + id).containsEntry("kind", "WALLET").containsEntry("balance", 0L);
    }

    @Test
    void customers_list_only_their_own_wallets_in_the_order_they_opened_them() {
        var ana = api.newCustomer();
        var ben = api.newCustomer();
        var first = ana.openWallet("Daily");
        var second = ana.openWallet("Savings");
        ben.openWallet("Ben's");

        var list = ana.get("/api/wallets").json();

        assertThat(list.size()).isEqualTo(2);
        assertThat(list.get(0).path("id").asString()).isEqualTo(first);
        assertThat(list.get(1).path("id").asString()).isEqualTo(second);
    }

    @Test
    void someone_elses_wallet_looks_like_it_does_not_exist_but_admins_can_see_it() {
        var ana = api.newCustomer();
        var wallet = ana.openWallet("Daily");

        assertThat(api.newCustomer().get("/api/wallets/" + wallet).status()).isEqualTo(404);
        assertThat(api.newCustomer().get("/api/wallets/" + wallet + "/status-changes").status()).isEqualTo(404);
        assertThat(api.newCustomer().get("/api/wallets/" + UUID.randomUUID()).status()).isEqualTo(404);
        assertThat(ana.get("/api/wallets/" + wallet).status()).isEqualTo(200);
        assertThat(api.admin().get("/api/wallets/" + wallet).status()).isEqualTo(200);
    }

    @Test
    void a_customer_can_have_at_most_five_wallets() {
        var customer = api.newCustomer();
        for (int i = 1; i <= 5; i++) {
            customer.openWallet("Wallet " + i);
        }

        var sixth = customer.post("/api/wallets", Map.of("name", "One too many"));

        assertThat(sixth.status()).isEqualTo(409);
        assertThat(sixth.text("title")).isEqualTo("Wallet limit reached");
    }

    @Test
    void ten_simultaneous_requests_still_open_only_five_wallets() throws Exception {
        var customer = api.newCustomer();
        var statuses = new ArrayList<Integer>();
        try (var pool = Executors.newFixedThreadPool(10)) {
            var futures = new ArrayList<Future<Integer>>();
            for (int i = 0; i < 10; i++) {
                var name = "Race " + i;
                futures.add(pool.submit((Callable<Integer>) () -> customer.post("/api/wallets", Map.of("name", name)).status()));
            }
            for (var f : futures) {
                statuses.add(f.get());
            }
        }

        assertThat(statuses).filteredOn(s -> s == 201).hasSize(5);
        assertThat(statuses).filteredOn(s -> s == 409).hasSize(5);
        assertThat(customer.get("/api/wallets").json().size()).isEqualTo(5);
    }

    @Test
    void only_customers_open_wallets() {
        var response = api.admin().post("/api/wallets", Map.of("name", "Staff wallet"));

        assertThat(response.status()).isEqualTo(403);
    }

    @Test
    void a_wallet_name_is_required() {
        var response = api.newCustomer().post("/api/wallets", Map.of("name", " "));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.json().path("errors").has("name")).isTrue();
    }

    @Test
    void an_admin_freezes_and_unfreezes_a_wallet_and_each_change_is_recorded() {
        var owner = api.newCustomer();
        var wallet = owner.openWallet("Daily");
        var admin = api.admin();
        var adminId = admin.get("/api/auth/me").text("id");

        var frozen = admin.post("/api/admin/wallets/" + wallet + "/freeze", reason("Suspicious activity reported"));
        var frozenAgain = admin.post("/api/admin/wallets/" + wallet + "/freeze", reason("Again"));
        var active = admin.post("/api/admin/wallets/" + wallet + "/unfreeze", reason("Checked with the customer"));
        var history = owner.get("/api/wallets/" + wallet + "/status-changes").json();

        assertThat(frozen.text("status")).isEqualTo("FROZEN");
        assertThat(frozenAgain.status()).isEqualTo(409);
        assertThat(active.text("status")).isEqualTo("ACTIVE");
        assertThat(history.size()).isEqualTo(2);
        assertThat(history.get(0).path("from").asString()).isEqualTo("ACTIVE");
        assertThat(history.get(0).path("to").asString()).isEqualTo("FROZEN");
        assertThat(history.get(0).path("reason").asString()).isEqualTo("Suspicious activity reported");
        assertThat(history.get(0).path("actor").asString()).isEqualTo("admin:" + adminId);
        assertThat(history.get(1).path("to").asString()).isEqualTo("ACTIVE");
    }

    @Test
    void freezing_needs_a_reason_an_existing_wallet_and_the_admin_role() {
        var owner = api.newCustomer();
        var wallet = owner.openWallet("Daily");

        assertThat(api.admin().post("/api/admin/wallets/" + wallet + "/freeze", reason("")).status()).isEqualTo(400);
        assertThat(api.admin().post("/api/admin/wallets/" + UUID.randomUUID() + "/freeze", reason("Fraud check")).status()).isEqualTo(404);
        assertThat(owner.post("/api/admin/wallets/" + wallet + "/freeze", reason("Fraud check")).status()).isEqualTo(403);
        assertThat(owner.get("/api/wallets/" + wallet).text("status")).isEqualTo("ACTIVE");
    }

    @Test
    void simultaneous_freezes_record_one_change() throws Exception {
        var wallet = api.newCustomer().openWallet("Daily");
        var admin = api.admin();
        var statuses = new ArrayList<Integer>();
        try (var pool = Executors.newFixedThreadPool(6)) {
            var futures = new ArrayList<Future<Integer>>();
            for (int i = 0; i < 6; i++) {
                futures.add(pool.submit((Callable<Integer>) () ->
                        admin.post("/api/admin/wallets/" + wallet + "/freeze", reason("Fraud check")).status()));
            }
            for (var f : futures) {
                statuses.add(f.get());
            }
        }

        assertThat(statuses).filteredOn(s -> s == 200).hasSize(1);
        assertThat(statuses).filteredOn(s -> s == 409).hasSize(5);
        var changes = jdbc.sql("SELECT count(*) FROM wallet_status_changes WHERE wallet_id = ?").param(UUID.fromString(wallet))
                .query(Long.class).single();
        assertThat(changes).isEqualTo(1);
    }

    @Test
    void admins_page_through_all_wallets_and_filter_by_status() {
        var wallet = api.newCustomer().openWallet("To freeze");
        var admin = api.admin();
        admin.post("/api/admin/wallets/" + wallet + "/freeze", reason("Fraud check"));

        var frozen = admin.get("/api/admin/wallets?status=FROZEN&pageSize=100").json();
        var firstPage = admin.get("/api/admin/wallets?page=1&pageSize=2").json();
        var tooBig = admin.get("/api/admin/wallets?pageSize=1000");

        assertThat(frozen.path("items").valueStream().map(w -> w.path("status").asString())).containsOnly("FROZEN");
        assertThat(frozen.path("items").valueStream().map(w -> w.path("id").asString())).contains(wallet);
        assertThat(firstPage.path("items").size()).isEqualTo(2);
        assertThat(firstPage.path("page").asInt()).isEqualTo(1);
        assertThat(firstPage.path("totalItems").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(tooBig.status()).isEqualTo(400);
    }
}
