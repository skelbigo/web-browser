package ua.kpi.comsys.browser.storage;

import java.io.IOException;
import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class InspectionService {
    public CompletableFuture<Long> save(InspectionSnapshot snapshot) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return new InspectionStore(InspectionStore.localDataSource()).save(snapshot);
            } catch (IOException | SQLException error) {
                throw new CompletionException(error);
            }
        });
    }
}
