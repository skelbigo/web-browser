package ua.kpi.comsys.browser.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletionException;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;

class InspectionServiceTest {
    private static final InspectionSnapshot SNAPSHOT =
            new InspectionSnapshot("https://example.test/", Instant.EPOCH, List.of());

    @Test
    void returnsTheSavedInspectionId() throws Exception {
        var source = mock(DataSource.class);
        var connection = mock(Connection.class);
        var insert = mock(PreparedStatement.class);
        var result = mock(ResultSet.class);
        when(source.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(insert);
        when(insert.executeQuery()).thenReturn(result);
        when(result.next()).thenReturn(true);
        when(result.getLong(1)).thenReturn(12L);

        assertEquals(12L, new InspectionService(() -> source).save(SNAPSHOT).join());
        verify(connection).commit();
    }

    @Test
    void surfacesConfigurationErrorsThroughTheFuture() {
        var error = new IOException("Password file missing");
        var service = new InspectionService(() -> {
            throw error;
        });
        assertSame(error, assertThrows(CompletionException.class, () -> service.save(SNAPSHOT).join()).getCause());
    }
}
