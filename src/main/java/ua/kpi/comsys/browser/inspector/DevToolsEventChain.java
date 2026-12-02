package ua.kpi.comsys.browser.inspector;

import java.util.List;
import javax.swing.SwingUtilities;

final class DevToolsEventChain {
    private final List<DevToolsEventHandler> handlers;

    DevToolsEventChain(DevToolsEventHandler... handlers) {
        this.handlers = List.of(handlers);
    }

    void dispatch(String method, String arguments) {
        for (DevToolsEventHandler handler : handlers) {
            if (handler.accepts(method)) {
                SwingUtilities.invokeLater(() -> handler.handle(method, arguments));
                return;
            }
        }
    }
}
