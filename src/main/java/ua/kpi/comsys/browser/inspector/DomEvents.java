package ua.kpi.comsys.browser.inspector;

import ua.kpi.comsys.browser.engine.DevTools;

final class DomEvents implements DevToolsEventHandler {
    private static final String NODE_REQUESTED = "Overlay.inspectNodeRequested";
    private static final String MODE_CANCELED = "Overlay.inspectModeCanceled";

    private final DomPanel panel;

    DomEvents(DomPanel panel) {
        this.panel = panel;
    }

    @Override
    public boolean accepts(String method) {
        return NODE_REQUESTED.equals(method) || MODE_CANCELED.equals(method);
    }

    @Override
    public void handle(String method, String arguments) {
        if (NODE_REQUESTED.equals(method)) {
            panel.inspectNode(DevTools.object(arguments).get("backendNodeId").getAsInt());
        } else {
            panel.cancelPicking();
        }
    }
}
