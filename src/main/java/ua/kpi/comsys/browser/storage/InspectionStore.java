package ua.kpi.comsys.browser.storage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;
import java.time.ZoneOffset;
import java.util.List;
import javax.sql.DataSource;

import org.postgresql.ds.PGSimpleDataSource;

final class InspectionStore {
    private static final Path PASSWORD_FILE = Path.of("data", "postgresql.password");
    private static final String LOCAL_HOST = "127.0.0.1";
    private static final int LOCAL_PORT = 55432;
    private static final String DATABASE_NAME = "browser_inspections";
    private static final String DATABASE_USER = "browser_inspector";
    private static final int LOGIN_TIMEOUT_SECONDS = 5;
    private static final int SOCKET_TIMEOUT_SECONDS = 15;

    private final DataSource dataSource;

    InspectionStore(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    static PGSimpleDataSource localDataSource() throws IOException {
        if (!Files.isRegularFile(PASSWORD_FILE)) {
            throw new IOException("Відсутній файл data/postgresql.password. Див. інструкцію запуску PostgreSQL.");
        }
        String password = Files.readString(PASSWORD_FILE).strip();
        if (password.isEmpty()) {
            throw new IOException("Файл data/postgresql.password порожній.");
        }

        var source = new PGSimpleDataSource();
        source.setServerNames(new String[]{LOCAL_HOST});
        source.setPortNumbers(new int[]{localPort()});
        source.setDatabaseName(DATABASE_NAME);
        source.setUser(DATABASE_USER);
        source.setPassword(password);
        source.setLoginTimeout(LOGIN_TIMEOUT_SECONDS);
        source.setSocketTimeout(SOCKET_TIMEOUT_SECONDS);
        return source;
    }

    private static int localPort() throws IOException {
        String value = System.getenv("BROWSER_POSTGRES_PORT");
        if (value == null) {
            return LOCAL_PORT;
        }
        try {
            int port = Integer.parseInt(value);
            if (port > 0 && port <= 65_535) {
                return port;
            }
        } catch (NumberFormatException error) {
            throw new IOException("BROWSER_POSTGRES_PORT має містити номер порту.", error);
        }
        throw new IOException("BROWSER_POSTGRES_PORT має бути в межах від 1 до 65535.");
    }

    long save(InspectionSnapshot snapshot) throws SQLException {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                ensureSchema(connection);
                long inspectionId = insertSession(connection, snapshot);
                insertResources(connection, inspectionId, snapshot.resources());
                connection.commit();
                return inspectionId;
            } catch (SQLException | RuntimeException error) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackError) {
                    error.addSuppressed(rollbackError);
                }
                throw error;
            }
        }
    }

    private static void ensureSchema(Connection connection) throws SQLException {
        if (hasTables(connection)) {
            return;
        }
        try (var statement = connection.createStatement()) {
            statement.execute("SELECT pg_advisory_xact_lock(hashtext(current_schema() || '.inspection_sessions'))");
        }
        if (hasTables(connection)) {
            return;
        }
        try (var schema = InspectionStore.class.getResourceAsStream("/inspection-schema.sql");
                var statement = connection.createStatement()) {
            if (schema == null) {
                throw new SQLException("Файл схеми перевірок відсутній.");
            }
            statement.execute(new String(schema.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException error) {
            throw new SQLException("Не вдалося прочитати схему перевірок.", error);
        }
    }

    private static boolean hasTables(Connection connection) throws SQLException {
        try (var statement = connection.createStatement();
                var rows = statement.executeQuery("""
                        SELECT to_regclass('inspection_sessions') IS NOT NULL
                               AND to_regclass('resource_requests') IS NOT NULL
                        """)) {
            return rows.next() && rows.getBoolean(1);
        }
    }

    private static long insertSession(Connection connection, InspectionSnapshot snapshot) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO inspection_sessions (page_url, saved_at)
                VALUES (?, ?) RETURNING id
                """)) {
            statement.setString(1, snapshot.pageUrl());
            statement.setObject(2, snapshot.savedAt().atOffset(ZoneOffset.UTC));
            try (var result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("PostgreSQL did not return an inspection ID.");
                }
                return result.getLong(1);
            }
        }
    }

    private static void insertResources(Connection connection, long inspectionId,
                                        List<InspectionSnapshot.Resource> resources) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO resource_requests
                        (inspection_id, url, type, mime_type, status_code, finished, error)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """)) {
            for (InspectionSnapshot.Resource resource : resources) {
                statement.setLong(1, inspectionId);
                statement.setString(2, resource.url());
                statement.setString(3, resource.type());
                statement.setString(4, resource.mimeType());
                if (resource.status() == 0) {
                    statement.setNull(5, Types.INTEGER);
                } else {
                    statement.setInt(5, resource.status());
                }
                statement.setBoolean(6, resource.finished());
                statement.setString(7, resource.error());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }
}
