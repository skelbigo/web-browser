package ua.kpi.comsys.browser.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InspectionStoreConfigurationTest {
    @TempDir
    Path settings;

    @Test
    void readsThePasswordFileAndBuildsTheLocalConnection() throws Exception {
        Path password = settings.resolve("postgresql.password");
        assertThrows(IOException.class, () -> InspectionStore.localDataSource(password));
        Files.writeString(password, " \n");
        assertThrows(IOException.class, () -> InspectionStore.localDataSource(password));

        Files.writeString(password, "example-token\n");
        var source = InspectionStore.localDataSource(password);
        assertEquals("127.0.0.1", source.getServerNames()[0]);
        assertEquals(55432, source.getPortNumbers()[0]);
        assertEquals("browser_inspections", source.getDatabaseName());
        assertEquals("browser_inspector", source.getUser());
        assertEquals("example-token", source.getPassword());
    }

    @Test
    void preservesTheOriginalErrorIfRollbackAlsoFails() throws Exception {
        var source = mock(DataSource.class);
        var connection = mock(Connection.class);
        var insert = mock(PreparedStatement.class);
        var insertedId = mock(ResultSet.class);
        var rollbackError = new SQLException("Connection was closed");
        when(source.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(insert);
        when(insert.executeQuery()).thenReturn(insertedId);
        doThrow(rollbackError).when(connection).rollback();

        var snapshot = new InspectionSnapshot("https://example.test/", Instant.EPOCH, List.of());
        var failure = assertThrows(SQLException.class, () -> new InspectionStore(source).save(snapshot));

        assertEquals("PostgreSQL did not return an inspection ID.", failure.getMessage());
        assertSame(rollbackError, failure.getSuppressed()[0]);
        verify(connection).rollback();
        verify(connection).close();
    }
}
