package ua.kpi.comsys.browser.inspector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

class DevToolsEventChainTest {
    @Test
    void dispatchesOnlyToTheFirstMatchingHandlerOnTheSwingThread() throws Exception {
        var handled = new ArrayList<String>();
        var eventThreads = new ArrayList<Boolean>();
        var chain = new DevToolsEventChain(
                handler("network", "Network.", handled, eventThreads),
                handler("overlay", "Overlay.", handled, eventThreads),
                handler("later overlay", "Overlay.", handled, eventThreads));

        chain.dispatch("Overlay.inspectNodeRequested", "{}");
        chain.dispatch("Network.loadingFinished", "{}");
        chain.dispatch("DOM.documentUpdated", "{}");
        SwingUtilities.invokeAndWait(() -> { });

        assertEquals(List.of("overlay", "network"), handled);
        assertTrue(eventThreads.stream().allMatch(Boolean::booleanValue));
    }

    private static DevToolsEventHandler handler(String name, String prefix, List<String> handled,
                                                List<Boolean> eventThreads) {
        return new DevToolsEventHandler() {
            @Override
            public boolean accepts(String method) {
                return method.startsWith(prefix);
            }

            @Override
            public void handle(String method, String arguments) {
                handled.add(name);
                eventThreads.add(SwingUtilities.isEventDispatchThread());
            }
        };
    }
}
