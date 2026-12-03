package ir.mofid.balance;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
abstract class AbstractPostgresIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("balance")
            .withUsername("balance")
            .withPassword("balance");

    @Autowired
    protected TestRestTemplate rest;

    @Autowired
    protected JdbcTemplate jdbc;

    protected static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {
            };

    protected static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(120);

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> 32);
    }

    @BeforeEach
    void cleanDatabase() {
        jdbc.update("DELETE FROM balance_transactions");
        jdbc.update("DELETE FROM accounts");
    }

    protected HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    protected <T> HttpEntity<T> json(T body) {
        return new HttpEntity<>(body, jsonHeaders());
    }

    protected ResponseEntity<Map<String, Object>> post(String path, Map<String, Object> body) {
        return rest.exchange(path, HttpMethod.POST, json(body), MAP_TYPE);
    }

    protected ResponseEntity<Map<String, Object>> get(String path) {
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(jsonHeaders()), MAP_TYPE);
    }

    protected void createAccount(String accountId) {
        var response = post("/api/v1/accounts", Map.of("accountId", accountId));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    protected long balanceViaApi(String accountId) {
        var response = get("/api/v1/accounts/" + accountId + "/balance");
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return ((Number) response.getBody().get("balance")).longValue();
    }

    protected long balanceOf(String accountId) {
        Long balance = jdbc.queryForObject(
                "SELECT balance FROM accounts WHERE account_id = ?", Long.class, accountId);
        if (balance == null) {
            throw new AssertionError("Account not found in DB: " + accountId);
        }
        return balance.longValue();
    }

    protected int claimCount(String transactionId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM balance_transactions WHERE transaction_id = ?",
                Integer.class, transactionId);
        return count == null ? 0 : count.intValue();
    }
}
