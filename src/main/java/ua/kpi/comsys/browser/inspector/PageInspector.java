package ua.kpi.comsys.browser.inspector;

import java.awt.Dimension;
import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;

import org.cef.browser.CefDevToolsClient;
import ua.kpi.comsys.browser.engine.DevTools;

public final class PageInspector {
    private final JTabbedPane tabs = new JTabbedPane();
    private final DomPanel dom = new DomPanel();

    public PageInspector() {
        tabs.addTab("HTML", dom);
        tabs.setMinimumSize(new Dimension(295, 100));
    }

    public JComponent component() {
        return tabs;
    }

    public void attach(CefDevToolsClient client) {
        if (client != null) {
            var tools = new DevTools(client);
            tools.addListener(this::handleOverlayEvent);
            dom.attach(tools);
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
