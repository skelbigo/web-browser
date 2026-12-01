package ua.kpi.comsys.browser.inspector;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.table.AbstractTableModel;

import com.google.gson.JsonObject;
import ua.kpi.comsys.browser.engine.DevTools;
import ua.kpi.comsys.browser.storage.InspectionSnapshot;

final class ResourceTableModel extends AbstractTableModel {
    private static final List<String> COLUMNS = List.of("Тип", "Код", "Адреса");

    private final Map<String, Integer> rowByRequestId = new LinkedHashMap<>();
    private final List<NetworkResource> rows = new ArrayList<>();

    void clear() {
        rowByRequestId.clear();
        rows.clear();
        fireTableDataChanged();
    }

    NetworkResource row(int index) {
        return rows.get(index);
    }

    NetworkResource find(String requestId) {
        Integer rowIndex = rowByRequestId.get(requestId);
        return rowIndex == null ? null : rows.get(rowIndex);
    }

    List<InspectionSnapshot.Resource> snapshot() {
        return rows.stream()
                .map(resource -> new InspectionSnapshot.Resource(
                        resource.url, resource.type, resource.mimeType,
                        resource.status, resource.finished, resource.error))
                .toList();
    }

    void request(String requestId, String url, String type) {
        Integer existingRow = rowByRequestId.get(requestId);
        NetworkResource resource = new NetworkResource(requestId, url, type);
        if (existingRow != null) {
            rows.set(existingRow, resource);
            fireTableRowsUpdated(existingRow, existingRow);
            return;
        }
        int newRow = rows.size();
        rowByRequestId.put(requestId, newRow);
        rows.add(resource);
        fireTableRowsInserted(newRow, newRow);
    }

    NetworkResource response(String requestId, String type, JsonObject response) {
        String url = DevTools.text(response, "url");
        Integer index = rowByRequestId.get(requestId);
        if (index == null) {
            return null;
        }
        NetworkResource resource = rows.get(index);
        resource.type = type;
        resource.url = url;
        resource.mimeType = DevTools.text(response, "mimeType");
        resource.charset = DevTools.text(response, "charset");
        resource.status = response.get("status").getAsInt();
        fireTableRowsUpdated(index, index);
        return resource;
    }

    void redirect(String requestId, String type, JsonObject response) {
        NetworkResource resource = response(requestId, type, response);
        if (resource != null) {
            resource.redirected = true;
            finish(requestId, "");
            rowByRequestId.remove(requestId);
        }
    }

    NetworkResource finish(String requestId, String error) {
        Integer index = rowByRequestId.get(requestId);
        if (index == null) {
            return null;
        }
        NetworkResource resource = rows.get(index);
        resource.finished = true;
        resource.error = error;
        fireTableRowsUpdated(index, index);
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
    public Object getValueAt(int index, int column) {
        NetworkResource resource = row(index);
        return switch (column) {
            case 0 -> resource.type;
            case 1 -> resource.code();
            case 2 -> resource.url;
            default -> throw new IndexOutOfBoundsException(column);
        };
    }
}
