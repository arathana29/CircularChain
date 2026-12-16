package com.circularchain.support;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base class for tests that need a real PostgreSQL database.
 *
 * <p>By default the suite uses the database configured in
 * {@code application-test.yml} (localhost:5433/circularchain_test). Set the
 * environment variable {@code USE_TESTCONTAINERS=true} to start a throw-away
 * PostgreSQL 16 container with Testcontainers instead — the same tests run
 * either way.</p>
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class PostgresIntegrationTest {

    private static final PostgreSQLContainer<?> CONTAINER;

    static {
        boolean useContainers = Boolean.parseBoolean(
                System.getenv().getOrDefault("USE_TESTCONTAINERS", "false"));
        if (useContainers) {
            CONTAINER = new PostgreSQLContainer<>("postgres:16-alpine");
            CONTAINER.start();
        } else {
            CONTAINER = null;
        }
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        if (CONTAINER != null) {
            registry.add("spring.datasource.url", CONTAINER::getJdbcUrl);
            registry.add("spring.datasource.username", CONTAINER::getUsername);
            registry.add("spring.datasource.password", CONTAINER::getPassword);
        }
    }

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    /**
     * Removes transactional data between tests. TRUNCATE is used because the
     * ledger trigger deliberately blocks row-level DELETE on ledger_entry.
     * Reference data (materials, geography) is preserved.
     */
    protected void cleanDatabase() {
        jdbcTemplate.execute("""
                truncate table ledger_entry, payment, handover, lot_event, lot_edit_history, recycler_offer,
                    ai_prediction, lot_item, lot, refresh_token, consent_record, data_request,
                    audit_event, account, recycler_material, recycler, collector,
                    price_record, media_record restart identity cascade
                """);
    }
}
