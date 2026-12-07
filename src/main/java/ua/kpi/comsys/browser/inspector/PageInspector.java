package ua.kpi.comsys.browser.inspector;

import java.awt.Dimension;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;

import com.google.gson.JsonObject;
import org.cef.browser.CefDevToolsClient;
import ua.kpi.comsys.browser.engine.DevTools;
import ua.kpi.comsys.browser.storage.InspectionService;

public final class PageInspector {
    private static final int TOTAL_RESOURCE_BUFFER_BYTES = 48 * 1024 * 1024;
    private static final int RESOURCE_BUFFER_BYTES = 8 * 1024 * 1024;

    private final JTabbedPane tabs = new JTabbedPane();
    private final DomPanel dom = new DomPanel();
    private final ResourcesPanel resources;
    private final DevToolsEventChain events;

    public PageInspector(Consumer<String> navigate) {
        resources = new ResourcesPanel(navigate, new InspectionService());
        events = new DevToolsEventChain(resources.monitor(), new DomEvents(dom));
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
        resources.attach(tools);
        tools.addListener(events::dispatch);
        JsonObject limits = new JsonObject();
        limits.addProperty("maxTotalBufferSize", TOTAL_RESOURCE_BUFFER_BYTES);
        limits.addProperty("maxResourceBufferSize", RESOURCE_BUFFER_BYTES);
        tools.call("Page.enable")
                .thenCompose(ignored -> tools.call("Page.getFrameTree"))
                .thenCompose(frameTree -> tools.call("Network.enable", limits).thenApply(ignored -> frameTree))
                .whenComplete((frameTree, error) ->
                        SwingUtilities.invokeLater(() -> finishAttach(tools, frameTree, error, whenReady)));
    }

    private void finishAttach(DevTools tools, JsonObject frameTree, Throwable error, Runnable whenReady) {
        if (error != null) {
            resources.unavailable();
        } else {
            var mainFrame = frameTree.getAsJsonObject("frameTree").getAsJsonObject("frame");
            resources.monitor().setMainFrame(DevTools.text(mainFrame, "id"));
            dom.attach(tools);
        }
        whenReady.run();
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
