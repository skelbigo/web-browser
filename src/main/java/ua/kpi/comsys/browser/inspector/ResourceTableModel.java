package ua.kpi.comsys.browser.inspector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.table.AbstractTableModel;

import com.google.gson.JsonObject;
import ua.kpi.comsys.browser.engine.DevTools;
import ua.kpi.comsys.browser.storage.InspectionSnapshot;

final class ResourceTableModel extends AbstractTableModel {
    private static final List<String> COLUMNS = List.of("Тип", "Код", "Адреса");

    private final Map<String, Integer> rowIndexByRequestId = new HashMap<>();
    private final List<NetworkResource> rows = new ArrayList<>();

    void clear() {
        rowIndexByRequestId.clear();
        rows.clear();
        fireTableDataChanged();
    }

    NetworkResource row(int rowIndex) {
        return rows.get(rowIndex);
    }

    NetworkResource find(String requestId) {
        Integer rowIndex = rowIndexByRequestId.get(requestId);
        return rowIndex == null ? null : rows.get(rowIndex);
    }

    List<InspectionSnapshot.Resource> snapshot() {
        return rows.stream()
                .map(resource -> new InspectionSnapshot.Resource(
                        resource.url,
                        resource.type,
                        resource.mimeType,
                        resource.status,
                        resource.finished,
                        resource.error))
                .toList();
    }

    void request(String requestId, String url, String type) {
        Integer existingRowIndex = rowIndexByRequestId.get(requestId);
        NetworkResource resource = new NetworkResource(requestId, url, type);
        if (existingRowIndex != null) {
            rows.set(existingRowIndex, resource);
            fireTableRowsUpdated(existingRowIndex, existingRowIndex);
            return;
        }
        int newRowIndex = rows.size();
        rowIndexByRequestId.put(requestId, newRowIndex);
        rows.add(resource);
        fireTableRowsInserted(newRowIndex, newRowIndex);
    }

    NetworkResource response(String requestId, String type, JsonObject response) {
        String url = DevTools.text(response, "url");
        if (!rowIndexByRequestId.containsKey(requestId)) {
            request(requestId, url, type);
        }
        int rowIndex = rowIndexByRequestId.get(requestId);
        NetworkResource resource = rows.get(rowIndex);
        resource.type = type;
        resource.url = url;
        resource.mimeType = DevTools.text(response, "mimeType");
        resource.charset = DevTools.text(response, "charset");
        resource.status = response.get("status").getAsInt();
        fireTableRowsUpdated(rowIndex, rowIndex);
        return resource;
    }

    NetworkResource finish(String requestId, String error) {
        Integer rowIndex = rowIndexByRequestId.get(requestId);
        if (rowIndex == null) {
            return null;
        }
        NetworkResource resource = rows.get(rowIndex);
        resource.finished = true;
        resource.error = error;
        fireTableRowsUpdated(rowIndex, rowIndex);
        return resource;
    }

    @Override
    public int getRowCount() {
        return rows.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.size();
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS.get(column);
    }

    @Override
    public Object getValueAt(int rowIndex, int column) {
        NetworkResource resource = rows.get(rowIndex);
        return switch (column) {
            case 0 -> resource.type;
            case 1 -> resource.code();
            case 2 -> resource.url;
            default -> throw new IndexOutOfBoundsException(column);
        };
    }
}
