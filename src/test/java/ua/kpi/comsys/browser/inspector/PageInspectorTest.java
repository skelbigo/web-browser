package ua.kpi.comsys.browser.inspector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static ua.kpi.comsys.browser.testing.SwingTest.awaitOnEdt;
import static ua.kpi.comsys.browser.testing.SwingTest.find;
import static ua.kpi.comsys.browser.testing.SwingTest.onEdt;
import static ua.kpi.comsys.browser.testing.SwingTest.runOnEdt;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.JTree;

import org.cef.browser.CefDevToolsClient;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import ua.kpi.comsys.browser.engine.DevTools;

class PageInspectorTest {
    private static final String FRAME_TREE = """
            {"frameTree":{"frame":{"id":"main"}}}
            """;
    private static final String DOCUMENT = """
            {"root":{"nodeName":"#document","nodeType":9,"backendNodeId":1,"children":[
              {"nodeName":"HTML","nodeType":10,"backendNodeId":4},
              {"nodeName":"MAIN","nodeType":1,"backendNodeId":2,"attributes":["id","demo"],"children":[
                {"nodeName":"H1","nodeType":1,"backendNodeId":3}
              ]}
            ]}}
            """;

    @Test
    void refreshesTheDocumentAndSelectsTheNodeReportedByChromium() throws Exception {
        var client = mock(CefDevToolsClient.class);
        when(client.executeDevToolsMethod(anyString(), anyString())).thenAnswer(call ->
                CompletableFuture.completedFuture(switch (call.getArgument(0, String.class)) {
                    case "Page.getFrameTree" -> FRAME_TREE;
                    case "DOM.getDocument" -> DOCUMENT;
                    default -> "{}";
                }));
        var inspector = onEdt(() -> new PageInspector(url -> { }));
        var tabs = (JTabbedPane) inspector.component();
        var ready = new AtomicBoolean();
        runOnEdt(() -> inspector.attach(client, () -> ready.set(true)));
        awaitOnEdt("attach the inspector", ready::get);

        var listener = ArgumentCaptor.forClass(CefDevToolsClient.EventListener.class);
        verify(client).addEventListener(listener.capture());
        var tree = onEdt(() -> find(tabs, JTree.class));
        var dom = (DomPanel) onEdt(() -> tabs.getComponentAt(0));
        var details = onEdt(() -> find(dom, JTextArea.class));
        var picker = onEdt(() -> find(dom, JToggleButton.class));

        runOnEdt(() -> {
            inspector.setPageAvailable(true);
            inspector.refreshDocument();
        });
        awaitOnEdt("populate the HTML tree", () -> "#document".equals(tree.getModel().getRoot().toString()));
        awaitOnEdt("enable element selection", picker::isEnabled);
        runOnEdt(picker::doClick);
        listener.getValue().onEvent("Overlay.inspectNodeRequested", "{\"backendNodeId\":2}");
        awaitOnEdt("select the requested element", () -> "<main>\nid = demo".equals(details.getText()));
        assertFalse(onEdt(picker::isSelected));
        assertEquals("<main> #demo", onEdt(() -> tree.getLastSelectedPathComponent().toString()));

        runOnEdt(picker::doClick);
        listener.getValue().onEvent("Overlay.inspectModeCanceled", "{}");
        awaitOnEdt("leave element selection", () -> !picker.isSelected());
        runOnEdt(picker::doClick);
        listener.getValue().onEvent("Overlay.inspectNodeRequested", "{\"backendNodeId\":99}");
        awaitOnEdt("report a missing node", () -> details.getText().contains("Елемент не знайдено"));
        runOnEdt(picker::doClick);
        runOnEdt(() -> tabs.setSelectedIndex(1));
        assertFalse(onEdt(picker::isSelected));
        runOnEdt(() -> tabs.setSelectedIndex(0));
        listener.getValue().onEvent("DOM.documentUpdated", "{}");
        listener.getValue().onEvent("Overlay.inspectNodeRequested", "{\"backendNodeId\":3}");

        runOnEdt(inspector::clearDocument);
        assertFalse(onEdt(picker::isEnabled));
        assertEquals("HTML", onEdt(() -> tree.getModel().getRoot().toString()));
    }

    @Test
    void keepsTheBrowserUsableWhenDevToolsIsUnavailable() throws Exception {
        var inspector = onEdt(() -> new PageInspector(url -> { }));
        var ready = new AtomicBoolean();
        runOnEdt(() -> inspector.attach(null, () -> ready.set(true)));
        awaitOnEdt("continue without a DevTools client", ready::get);
        assertUnavailable(inspector);

        var client = mock(CefDevToolsClient.class);
        when(client.executeDevToolsMethod(anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Protocol unavailable")));
        ready.set(false);
        runOnEdt(() -> inspector.attach(client, () -> ready.set(true)));
        awaitOnEdt("continue after a DevTools error", ready::get);
        assertUnavailable(inspector);
    }

    @Test
    void discardsOldTreeResultsAndShowsARefreshFailure() throws Exception {
        var client = mock(CefDevToolsClient.class);
        var outdated = new CompletableFuture<String>();
        var failed = CompletableFuture.<String>failedFuture(new IllegalStateException("Page changed"));
        var leaf = CompletableFuture.completedFuture("""
                {"root":{"nodeName":"#document","nodeType":9,"backendNodeId":1}}
                """);
        when(client.executeDevToolsMethod(anyString(), anyString())).thenReturn(body("{}"));
        when(client.executeDevToolsMethod(eq("DOM.getDocument"), anyString()))
                .thenReturn(outdated).thenReturn(failed).thenReturn(leaf);
        var panel = onEdt(DomPanel::new);
        var tree = onEdt(() -> find(panel, JTree.class));
        var details = onEdt(() -> find(panel, JTextArea.class));
        var refresh = onEdt(() -> find(panel, JButton.class));

        runOnEdt(() -> {
            tree.setSelectionRow(0);
            panel.attach(new DevTools(client));
            refresh.doClick(0);
            panel.clearDocument();
        });
        outdated.completeExceptionally(new IllegalStateException("Outdated request"));
        runOnEdt(() -> { });
        assertEquals("HTML", onEdt(() -> tree.getModel().getRoot().toString()));
        assertEquals("", onEdt(details::getText));

        runOnEdt(refresh::doClick);
        awaitOnEdt("show a tree refresh error", () -> details.getText().contains("Не вдалося отримати"));
        runOnEdt(refresh::doClick);
        awaitOnEdt("show the next document", () -> "#document".equals(tree.getModel().getRoot().toString()));
    }

    @Test
    void disablesPickingWhenTheOverlayIsUnavailable() throws Exception {
        var client = mock(CefDevToolsClient.class);
        when(client.executeDevToolsMethod("DOM.enable", "{}")).thenReturn(body("{}"));
        when(client.executeDevToolsMethod("Overlay.enable", "{}"))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Overlay unsupported")));
        var panel = onEdt(DomPanel::new);
        var picker = onEdt(() -> find(panel, JToggleButton.class));
        runOnEdt(() -> {
            panel.setPageAvailable(true);
            panel.attach(new DevTools(client));
        });
        awaitOnEdt("report that the overlay is unsupported", () -> picker.getToolTipText().contains("не підтримує"));
        assertFalse(onEdt(picker::isEnabled));
    }

    @Test
    void recoversFromPickerErrorsWithoutReactivatingAnOldSelection() throws Exception {
        var client = mock(CefDevToolsClient.class);
        when(client.executeDevToolsMethod(anyString(), anyString())).thenReturn(body("{}"));
        var firstSearch = CompletableFuture.<String>failedFuture(new IllegalStateException("Search rejected"));
        var staleSearch = new CompletableFuture<String>();
        var failedCancel = new CompletableFuture<String>();
        String setMode = "Overlay.setInspectMode";
        when(client.executeDevToolsMethod(eq(setMode), contains("searchForNode")))
                .thenReturn(firstSearch).thenReturn(staleSearch);
        when(client.executeDevToolsMethod(setMode, "{\"mode\":\"none\",\"highlightConfig\":{}}"))
                .thenReturn(body("{}")).thenReturn(failedCancel);

        var panel = onEdt(DomPanel::new);
        var picker = onEdt(() -> find(panel, JToggleButton.class));
        var details = onEdt(() -> find(panel, JTextArea.class));
        runOnEdt(() -> {
            panel.setPageAvailable(true);
            panel.attach(new DevTools(client));
        });
        awaitOnEdt("enable picking", picker::isEnabled);
        runOnEdt(picker::doClick);
        awaitOnEdt("reset a rejected picker mode", () -> !picker.isSelected() && !details.getText().isEmpty());
        runOnEdt(() -> {
            details.setText("");
            picker.doClick(0);
            assertTrue(picker.isSelected());
            picker.doClick(0);
        });
        staleSearch.completeExceptionally(new IllegalStateException("Old request rejected"));
        runOnEdt(() -> { });
        assertEquals("", onEdt(details::getText));
        failedCancel.completeExceptionally(new IllegalStateException("Cancel rejected"));
        awaitOnEdt("report a cancellation error", () -> details.getText().contains("Не вдалося змінити"));
        assertFalse(onEdt(picker::isSelected));
    }

    private static CompletableFuture<String> body(String response) {
        return CompletableFuture.completedFuture(response);
    }

    private static void assertUnavailable(PageInspector inspector) throws Exception {
        var label = onEdt(() -> find(inspector.component(), JLabel.class,
                candidate -> "Інспектор недоступний".equals(candidate.getText())));
        assertEquals("Інспектор недоступний", onEdt(label::getText));
    }
}
