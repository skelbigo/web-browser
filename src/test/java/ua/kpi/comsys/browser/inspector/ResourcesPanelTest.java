package ua.kpi.comsys.browser.inspector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static ua.kpi.comsys.browser.testing.SwingTest.awaitOnEdt;
import static ua.kpi.comsys.browser.testing.SwingTest.find;
import static ua.kpi.comsys.browser.testing.SwingTest.onEdt;
import static ua.kpi.comsys.browser.testing.SwingTest.runOnEdt;

import java.awt.event.ActionEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;

import com.google.gson.JsonObject;
import org.cef.browser.CefDevToolsClient;
import org.junit.jupiter.api.Test;
import ua.kpi.comsys.browser.engine.DevTools;
import ua.kpi.comsys.browser.storage.InspectionService;
import ua.kpi.comsys.browser.storage.InspectionSnapshot;

class ResourcesPanelTest {
    private static final String PAGE = "https://example.test/";
    private static final String CSS = PAGE + "style.css";

    @Test
    void previewsTheSelectedResourceAndIgnoresOutdatedResponses() throws Exception {
        var client = mock(CefDevToolsClient.class);
        var cssBody = new CompletableFuture<String>();
        when(client.executeDevToolsMethod("Network.getResponseBody", "{\"requestId\":\"style\"}"))
                .thenReturn(cssBody);
        when(client.executeDevToolsMethod("Network.getResponseBody", "{\"requestId\":\"doc\"}"))
                .thenReturn(body("<main>Example</main>"));
        when(client.executeDevToolsMethod("Network.getResponseBody", "{\"requestId\":\"script\"}"))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Body evicted")));
        var navigation = new ArrayList<String>();
        var panel = onEdt(() -> new ResourcesPanel(navigation::add, mock(InspectionService.class)));
        var table = onEdt(() -> find(panel, JTable.class));
        var preview = onEdt(() -> find(panel, JTextArea.class));
        var open = onEdt(() -> find(panel, JButton.class, button -> "Відкрити ресурс".equals(button.getText())));
        runOnEdt(() -> {
            panel.attach(new DevTools(client));
            navigate(panel);
            load(panel, "doc", PAGE, "Document", "text/html");
            load(panel, "style", CSS, "Stylesheet", "text/css");
            load(panel, "script", PAGE + "app.js", "Script", "text/javascript");
            load(panel, "image", PAGE + "raw", "Other", "application/octet-stream");
        });

        runOnEdt(() -> table.setRowSelectionInterval(1, 1));
        assertEquals("Отримання вмісту…", onEdt(preview::getText));
        runOnEdt(() -> table.setRowSelectionInterval(0, 0));
        awaitOnEdt("preview the selected document", () -> "<main>Example</main>".equals(preview.getText()));
        cssBody.complete("{\"body\":\"body {}\",\"base64Encoded\":false}");

        runOnEdt(() -> table.setRowSelectionInterval(1, 1));
        awaitOnEdt("preview the stylesheet", () -> "body {}".equals(preview.getText()));
        runOnEdt(open::doClick);
        assertEquals(List.of(CSS), navigation);
        runOnEdt(() -> table.setRowSelectionInterval(2, 2));
        awaitOnEdt("report an unavailable body", () -> preview.getText().contains("не зберіг вміст"));
        runOnEdt(() -> table.setRowSelectionInterval(3, 3));
        assertTrue(onEdt(preview::getText).contains("переглянути цей формат"));
        runOnEdt(() -> panel.monitor().handle("Network.loadingFailed", """
                {"requestId":"image","errorText":"net::ERR_FAILED"}
                """));
        assertTrue(onEdt(preview::getText).contains("net::ERR_FAILED"));
        runOnEdt(table::clearSelection);
        assertFalse(onEdt(open::isEnabled));
        assertEquals("", onEdt(preview::getText));
    }

    @Test
    void savesTheCurrentInspectionAndShowsSuccessOrFailure() throws Exception {
        var inspections = mock(InspectionService.class);
        var successfulSave = new CompletableFuture<Long>();
        var failedSave = new CompletableFuture<Long>();
        var directFailure = new CompletableFuture<Long>();
        when(inspections.save(any(InspectionSnapshot.class)))
                .thenReturn(successfulSave).thenReturn(failedSave).thenReturn(directFailure);
        var panel = onEdt(() -> new ResourcesPanel(url -> { }, inspections));
        var save = onEdt(() -> find(panel, JButton.class, button -> "Зберегти перевірку".equals(button.getText())));
        assertFalse(onEdt(save::isEnabled));

        runOnEdt(() -> {
            navigate(panel);
            load(panel, "doc", PAGE, "Document", "text/html");
        });
        assertTrue(onEdt(save::isEnabled));
        runOnEdt(save::doClick);
        var status = onEdt(() -> find(panel, JLabel.class, label -> "Збереження…".equals(label.getText())));
        assertFalse(onEdt(save::isEnabled));
        successfulSave.complete(7L);
        awaitOnEdt("report the saved inspection", () -> "Збережено №7".equals(status.getText()));
        assertTrue(onEdt(save::isEnabled));

        runOnEdt(save::doClick);
        failedSave.completeExceptionally(new CompletionException(new IllegalStateException("Database unavailable")));
        awaitOnEdt("report a storage failure", () -> "Помилка збереження".equals(status.getText()));
        assertEquals("Database unavailable", onEdt(status::getToolTipText));

        runOnEdt(save::doClick);
        directFailure.completeExceptionally(new IllegalStateException("Connection refused"));
        awaitOnEdt("show the direct storage error", () -> "Connection refused".equals(status.getToolTipText()));
    }

    @Test
    void waitsForAnImageAndIgnoresActionsForASelectionThatIsNoLongerAvailable() throws Exception {
        var client = mock(CefDevToolsClient.class);
        var png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", png);
        var response = new JsonObject();
        response.addProperty("body", Base64.getEncoder().encodeToString(png.toByteArray()));
        response.addProperty("base64Encoded", true);
        when(client.executeDevToolsMethod("Network.getResponseBody", "{\"requestId\":\"image\"}"))
                .thenReturn(CompletableFuture.completedFuture(response.toString()));
        var navigated = new ArrayList<String>();
        var panel = onEdt(() -> new ResourcesPanel(navigated::add, mock(InspectionService.class)));
        var table = onEdt(() -> find(panel, JTable.class));
        var preview = onEdt(() -> find(panel, JTextArea.class));
        var open = onEdt(() -> find(panel, JButton.class, button -> "Відкрити ресурс".equals(button.getText())));

        runOnEdt(() -> {
            panel.attach(new DevTools(client));
            panel.monitor().handle("Network.requestWillBeSent", """
                    {"requestId":"image","type":"Image","request":{"url":"data:image/png;base64,AAAA"}}
                    """);
            table.getSelectionModel().setValueIsAdjusting(true);
            table.setRowSelectionInterval(0, 0);
            assertEquals("", preview.getText());
            table.getSelectionModel().setValueIsAdjusting(false);
            assertEquals("Ресурс завантажується…", preview.getText());
            assertFalse(open.isEnabled());
            invokeAction(open);
            panel.monitor().handle("Network.loadingFinished", "{\"requestId\":\"image\"}");
        });
        var resourceImage = onEdt(() -> find(panel, JLabel.class,
                label -> label.getHorizontalAlignment() == SwingConstants.CENTER));
        awaitOnEdt("show the image preview", () -> resourceImage.getIcon() != null);
        assertEquals(4, onEdt(() -> resourceImage.getIcon().getIconWidth()));

        runOnEdt(() -> {
            table.getSelectionModel().setSelectionInterval(20, 20);
            invokeAction(open);
        });
        assertTrue(navigated.isEmpty());
        assertEquals("", onEdt(preview::getText));
    }

    @Test
    void ignoresSaveActionsWithoutACompletedCurrentDocument() throws Exception {
        var inspections = mock(InspectionService.class);
        var panel = onEdt(() -> new ResourcesPanel(url -> { }, inspections));
        var table = onEdt(() -> find(panel, JTable.class));
        var save = onEdt(() -> find(panel, JButton.class, button -> "Зберегти перевірку".equals(button.getText())));
        runOnEdt(() -> {
            invokeAction(save);
            navigate(panel);
            load(panel, "doc", PAGE, "Document", "text/html");
            assertTrue(save.isEnabled());
            ((ResourceTableModel) table.getModel()).clear();
            invokeAction(save);
        });
        verifyNoInteractions(inspections);
    }

    private static void invokeAction(JButton button) {
        var action = new ActionEvent(button, ActionEvent.ACTION_PERFORMED, button.getActionCommand());
        for (var listener : button.getActionListeners()) {
            listener.actionPerformed(action);
        }
    }

    private static CompletableFuture<String> body(String text) {
        var body = new JsonObject();
        body.addProperty("body", text);
        body.addProperty("base64Encoded", false);
        return CompletableFuture.completedFuture(body.toString());
    }

    private static void navigate(ResourcesPanel panel) {
        panel.monitor().handle("Page.frameNavigated", """
                {"frame":{"id":"main","loaderId":"loader"}}
                """);
    }

    private static void load(ResourcesPanel panel, String id, String url, String type, String mimeType) {
        var monitor = panel.monitor();
        monitor.handle("Network.requestWillBeSent", """
                {"requestId":"%s","type":"%s","frameId":"main","loaderId":"loader","request":{"url":"%s"}}
                """.formatted(id, type, url));
        monitor.handle("Network.responseReceived", """
                {"requestId":"%s","type":"%s","response":{"url":"%s","mimeType":"%s","status":200}}
                """.formatted(id, type, url, mimeType));
        monitor.handle("Network.loadingFinished", """
                {"requestId":"%s"}
                """.formatted(id));
    }
}
