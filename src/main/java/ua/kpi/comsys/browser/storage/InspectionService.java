package ua.kpi.comsys.browser.storage;

import java.io.IOException;
import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.sql.DataSource;

public final class InspectionService {
    private final DataSourceFactory dataSource;

    public InspectionService() {
        this(InspectionStore::localDataSource);
    }

    InspectionService(DataSourceFactory dataSource) {
        this.dataSource = dataSource;
    }

    public CompletableFuture<Long> save(InspectionSnapshot snapshot) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return new InspectionStore(dataSource.open()).save(snapshot);
            } catch (IOException | SQLException error) {
                throw new CompletionException(error);
            }
        });
    }

    @FunctionalInterface
    interface DataSourceFactory {
        DataSource open() throws IOException;
    }
}
