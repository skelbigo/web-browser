package ua.kpi.comsys.browser.inspector;

import java.awt.Dimension;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;

import com.google.gson.JsonObject;
import org.cef.browser.CefDevToolsClient;
import ua.kpi.comsys.browser.engine.DevTools;

public final class PageInspector {
    private static final int TOTAL_RESOURCE_BUFFER_BYTES = 48 * 1024 * 1024;
    private static final int RESOURCE_BUFFER_BYTES = 8 * 1024 * 1024;

    private final JTabbedPane tabs = new JTabbedPane();
    private final DomPanel dom = new DomPanel();
    private final ResourcesPanel resources;

    public PageInspector(Consumer<String> navigate) {
        resources = new ResourcesPanel(navigate);
        tabs.addTab("HTML", dom);
        tabs.addTab("Ресурси", resources);
        tabs.setMinimumSize(new Dimension(295, 100));
        tabs.addChangeListener(event -> {
            if (tabs.getSelectedComponent() != dom) {
                dom.cancelPicking();
            }
        });
    }

    public JComponent component() {
        return tabs;
    }

    public void attach(CefDevToolsClient client, Runnable whenReady) {
        if (client == null) {
            resources.unavailable();
            whenReady.run();
            return;
        }
        var tools = new DevTools(client);
        tools.addListener(this::handleEvent);
        dom.attach(tools);
        resources.attach(tools);
        JsonObject limits = new JsonObject();
        limits.addProperty("maxTotalBufferSize", TOTAL_RESOURCE_BUFFER_BYTES);
        limits.addProperty("maxResourceBufferSize", RESOURCE_BUFFER_BYTES);
        tools.call("Page.enable")
                .thenCompose(ignored -> tools.call("Page.getFrameTree"))
                .thenCompose(frameTree -> tools.call("Network.enable", limits).thenApply(ignored -> frameTree))
                .whenComplete((frameTree, error) -> SwingUtilities.invokeLater(() -> {
                    if (error != null) {
                        resources.unavailable();
                    } else {
                        var mainFrame = frameTree.getAsJsonObject("frameTree").getAsJsonObject("frame");
                        resources.monitor().setMainFrame(DevTools.text(mainFrame, "id"));
                    }
                    whenReady.run();
                }));
    }

    private void handleEvent(String method, String arguments) {
        if (resources.monitor().accepts(method)) {
            SwingUtilities.invokeLater(() -> resources.monitor().handle(method, arguments));
        } else {
            handleOverlayEvent(method, arguments);
        }
    }

    private void handleOverlayEvent(String method, String arguments) {
        switch (method) {
            case "Overlay.inspectNodeRequested" -> {
                int backendId = DevTools.object(arguments).get("backendNodeId").getAsInt();
                SwingUtilities.invokeLater(() -> dom.inspectNode(backendId));
            }
            case "Overlay.inspectModeCanceled" -> SwingUtilities.invokeLater(dom::cancelPicking);
            default -> {
            }
        }
    }

    public void clearDocument() {
        dom.clearDocument();
    }

    public void setPageAvailable(boolean available) {
        dom.setPageAvailable(available);
    }

    public void refreshDocument() {
        dom.refreshDocument();
    }
}
