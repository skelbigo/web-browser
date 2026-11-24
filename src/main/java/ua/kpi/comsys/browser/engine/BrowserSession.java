package ua.kpi.comsys.browser.engine;

import java.awt.Component;
import javax.swing.SwingUtilities;

import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.OS;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.handler.CefLifeSpanHandlerAdapter;
import org.cef.handler.CefLoadHandlerAdapter;

public final class BrowserSession {
    private final CefBrowser browser;
    private boolean closing;

    public BrowserSession(CefApp app, Runnable onReady, Runnable onClosed) {
        CefClient client = app.createClient();
        client.addLoadHandler(new CefLoadHandlerAdapter() {
            @Override
            public void onLoadEnd(CefBrowser source, CefFrame frame, int status) {
                if (frame.isMain()) {
                    SwingUtilities.invokeLater(onReady);
                }
            }
        });
        client.addLifeSpanHandler(new CefLifeSpanHandlerAdapter() {
            @Override
            public void onBeforeClose(CefBrowser source) {
                if (source == browser) {
                    SwingUtilities.invokeLater(() -> {
                        onClosed.run();
                        if (OS.isMacintosh()) {
                            // JCEF 152 can deadlock when CefApp.dispose() closes its AppKit window on the Swing thread.
                            System.exit(0);
                        } else {
                            app.dispose();
                        }
                    });
                }
            }
        });
        browser = client.createBrowser("about:blank", false, false);
    }

    public Component component() {
        return browser.getUIComponent();
    }

    public void close() {
        if (closing) {
            return;
        }
        closing = true;
        browser.setCloseAllowed();
        browser.close(true);
    }
}
