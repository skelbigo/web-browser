package ua.kpi.comsys.browser.storage;

import java.io.IOException;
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
        return localDataSource(PASSWORD_FILE);
    }

    static PGSimpleDataSource localDataSource(Path passwordFile) throws IOException {
        if (!Files.isRegularFile(passwordFile)) {
            throw new IOException("Відсутній файл " + passwordFile + ". Див. інструкцію запуску PostgreSQL.");
        }
        String password = Files.readString(passwordFile).strip();
        if (password.isEmpty()) {
            throw new IOException("Файл " + passwordFile + " порожній.");
        }

        var source = new PGSimpleDataSource();
        source.setServerNames(new String[]{LOCAL_HOST});
        source.setPortNumbers(new int[]{LOCAL_PORT});
        source.setDatabaseName(DATABASE_NAME);
        source.setUser(DATABASE_USER);
        source.setPassword(password);
        source.setLoginTimeout(LOGIN_TIMEOUT_SECONDS);
        source.setSocketTimeout(SOCKET_TIMEOUT_SECONDS);
        return source;
    }

    long save(InspectionSnapshot snapshot) throws SQLException {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                long inspectionId = insertSession(connection, snapshot);
                insertResources(connection, inspectionId, snapshot.resources());
                connection.commit();
                return inspectionId;
            } catch (SQLException error) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackError) {
                    error.addSuppressed(rollbackError);
                }
                throw error;
            }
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
