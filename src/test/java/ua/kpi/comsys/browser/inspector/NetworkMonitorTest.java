package ua.kpi.comsys.browser.inspector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import ua.kpi.comsys.browser.storage.InspectionSnapshot;

class NetworkMonitorTest {
    private static final String START = "Network.requestWillBeSent";
    private static final String RESPONSE = "Network.responseReceived";
    private static final String FINISH = "Network.loadingFinished";
    private static final String FAIL = "Network.loadingFailed";
    private static final String NAVIGATE = "Page.frameNavigated";
    private static final String PAGE_URL = "http://example.test/";

    private final ResourceTableModel table = new ResourceTableModel();
    private final List<String> documents = new ArrayList<>();
    private final List<NetworkResource> updates = new ArrayList<>();
    private final NetworkMonitor monitor = new NetworkMonitor(table, () -> documents.add("changed"), updates::add);

    @Test
    void savesTheFinalDocumentAndItsResourcesAfterARedirect() {
        monitor.setMainFrame("main");
        start("old-photo", "Image", "main", "old-loader", PAGE_URL + "old.png");
        start("doc", "Document", "main", "loader", PAGE_URL + "redirect");
        start("doc", "Document", "main", "loader", PAGE_URL);
        assertEquals(List.of("changed"), documents);
        assertEquals(1, table.getRowCount());
        assertEquals(PAGE_URL, table.row(0).url);
        assertFalse(monitor.canSaveInspection());

        monitor.handle(NAVIGATE, """
                {"frame":{"id":"main","loaderId":"loader"}}
                """);
        assertNull(monitor.snapshot());
        reply("doc", "Document", PAGE_URL, "text/html", 200);
        monitor.handle(FINISH, """
                {"requestId":"doc"}
                """);
        assertTrue(monitor.canSaveInspection());

        start("image", "Image", "main", "loader", PAGE_URL + "example.png");
        monitor.handle(FAIL, """
                {"requestId":"image","errorText":"net::ERR_FAILED"}
                """);
        var snapshot = monitor.snapshot();
        assertEquals(PAGE_URL, snapshot.pageUrl());
        assertEquals(List.of(
                new InspectionSnapshot.Resource(PAGE_URL, "Document", "text/html", 200, true, ""),
                new InspectionSnapshot.Resource(PAGE_URL + "example.png", "Image", "", 0, true, "net::ERR_FAILED")),
                snapshot.resources());
        assertEquals("Збій", table.getValueAt(1, 1));
        assertEquals(table.row(1), updates.getLast());
    }

    @Test
    void tracksFrameChangesAndNeverSavesAStaleDocument() {
        monitor.setMainFrame("main");
        monitor.handle(NAVIGATE, """
                {"frame":{"id":"child","parentId":"main","loaderId":"child-loader"}}
                """);
        start("child", "Document", "child", "child-loader", PAGE_URL + "iframe");
        assertTrue(documents.isEmpty());

        start("doc", "Document", "main", "loader", PAGE_URL);
        monitor.handle(FINISH, """
                {"requestId":"doc"}
                """);
        monitor.handle(NAVIGATE, """
                {"frame":{"id":"main","loaderId":"different"}}
                """);
        assertFalse(monitor.canSaveInspection());

        monitor.handle(NAVIGATE, """
                {"frame":{"id":"main","loaderId":"local"}}
                """);
        start("local", "Document", "main", "local", "file:///tmp/local.html");
        monitor.handle(FINISH, """
                {"requestId":"local"}
                """);
        assertFalse(monitor.canSaveInspection());

        table.clear();
        assertFalse(monitor.canSaveInspection());
    }

    @Test
    void usesResponseMetadataWhenTheRequestWasMissed() {
        assertTrue(monitor.accepts(RESPONSE));
        assertFalse(monitor.accepts("DOM.enable"));
        assertThrows(IllegalArgumentException.class, () -> monitor.handle("DOM.enable", "{}"));
        monitor.handle(FINISH, """
                {"requestId":"unknown"}
                """);
        assertNull(updates.getLast());

        reply("styles", "Stylesheet", PAGE_URL + "style.css", "text/css", 204);
        assertEquals(1, table.getRowCount());
        assertEquals(3, table.getColumnCount());
        assertEquals("Адреса", table.getColumnName(2));
        assertEquals("Stylesheet", table.getValueAt(0, 0));
        assertEquals("204", table.getValueAt(0, 1));
        assertEquals(PAGE_URL + "style.css", table.getValueAt(0, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> table.getValueAt(0, 3));
        assertEquals("UTF-8", table.row(0).charset);
    }

    private void start(String id, String type, String frame, String loader, String url) {
        monitor.handle(START, """
                {"requestId":"%s","type":"%s","frameId":"%s","loaderId":"%s","request":{"url":"%s"}}
                """.formatted(id, type, frame, loader, url));
    }

    private void reply(String id, String type, String url, String mimeType, int status) {
        monitor.handle(RESPONSE, """
                {"requestId":"%s","type":"%s","response":{"url":"%s","mimeType":"%s","status":%d,"charset":"UTF-8"}}
                """.formatted(id, type, url, mimeType, status));
    }
}
