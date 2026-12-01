package ua.kpi.comsys.browser.storage;

import java.time.Instant;
import java.util.List;

public record InspectionSnapshot(String pageUrl, Instant savedAt, List<Resource> resources) {
    public InspectionSnapshot {
        resources = List.copyOf(resources);
    }

    public record Resource(String url, String type, String mimeType, int status, boolean finished, String error) {
    }
}
