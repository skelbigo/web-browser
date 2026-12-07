package ua.kpi.comsys.browser.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;

@EnabledIfEnvironmentVariable(named = "BROWSER_TEST_POSTGRES", matches = "1")
class InspectionStoreTest {
    private static final String PAGE_URL = "http://127.0.0.1:8765/";
    private static final Instant FIRST_CHECK = Instant.parse("2026-12-06T10:00:00Z");

    private PGSimpleDataSource dataSource;
    private String schema;

    @BeforeEach
    void prepareSchema() throws Exception {
        dataSource = InspectionStore.localDataSource();
        schema = "test_" + UUID.randomUUID().toString().replace("-", "");
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
        }
        dataSource.setCurrentSchema(schema);
        try (var sql = getClass().getResourceAsStream("/inspection-schema.sql");
                var connection = dataSource.getConnection();
                var statement = connection.createStatement()) {
            statement.execute(new String(sql.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @AfterEach
    void removeTestSchema() throws SQLException {
        if (schema != null) {
            try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            }
        }
    }

    @Test
    void storesSeparateInspectionsWithTheirResourceStatuses() throws Exception {
        long firstId = new InspectionStore(dataSource).save(new InspectionSnapshot(PAGE_URL, FIRST_CHECK,
                List.of(resource("logo.png", 404, true), resource("app.js", 0, false))));
        long secondId = new InspectionStore(dataSource).save(new InspectionSnapshot(
                PAGE_URL, FIRST_CHECK.plusSeconds(60), List.of(resource("logo.png", 200, true))));

        try (var connection = dataSource.getConnection();
                var query = connection.createStatement();
                var rows = query.executeQuery("""
                        SELECT s.id, s.saved_at, r.url, r.status_code, r.finished
                        FROM inspection_sessions s JOIN resource_requests r ON r.inspection_id = s.id
                        ORDER BY s.id, r.id
                        """)) {
            assertTrue(rows.next());
            assertEquals(firstId, rows.getLong("id"));
            assertEquals(FIRST_CHECK, rows.getObject("saved_at", OffsetDateTime.class).toInstant());
            assertEquals(PAGE_URL + "logo.png", rows.getString("url"));
            assertEquals(404, rows.getInt("status_code"));

            assertTrue(rows.next());
            assertEquals(firstId, rows.getLong("id"));
            assertEquals(PAGE_URL + "app.js", rows.getString("url"));
            assertNull(rows.getObject("status_code"));
            assertFalse(rows.getBoolean("finished"));

            assertTrue(rows.next());
            assertEquals(secondId, rows.getLong("id"));
            assertEquals(200, rows.getInt("status_code"));
            assertFalse(rows.next());
        }
    }

    @Test
    void rollsBackSessionAndResourcesWhenARecordCannotBeSaved() throws Exception {
        var store = new InspectionStore(dataSource);
        store.save(new InspectionSnapshot(PAGE_URL, FIRST_CHECK, List.of(resource("logo.png", 200, true))));
        var invalidResource = new InspectionSnapshot.Resource(null, "Image", "image/png", 200, true, "");

        assertThrows(SQLException.class, () -> store.save(new InspectionSnapshot(
                PAGE_URL, FIRST_CHECK.plusSeconds(60), List.of(resource("app.js", 200, true), invalidResource))));

        try (var connection = dataSource.getConnection();
                var query = connection.createStatement();
                var result = query.executeQuery("""
                        SELECT (SELECT COUNT(*) FROM inspection_sessions) AS sessions,
                               (SELECT COUNT(*) FROM resource_requests) AS resources
                        """)) {
            assertTrue(result.next());
            assertEquals(1, result.getInt("sessions"));
            assertEquals(1, result.getInt("resources"));
        }
    }

    private static InspectionSnapshot.Resource resource(String filename, int status, boolean finished) {
        return new InspectionSnapshot.Resource(PAGE_URL + filename, "Other", "", status, finished, "");
    }
}
