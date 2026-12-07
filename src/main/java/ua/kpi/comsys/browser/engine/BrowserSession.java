package ua.kpi.comsys.browser.engine;

import java.awt.Component;
import java.util.function.IntConsumer;
import javax.swing.SwingUtilities;

import com.google.gson.JsonPrimitive;
import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.OS;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefDevToolsClient;
import org.cef.browser.CefFrame;
import org.cef.handler.CefDisplayHandlerAdapter;
import org.cef.handler.CefLifeSpanHandlerAdapter;
import org.cef.handler.CefLoadHandlerAdapter;
import org.cef.network.CefRequest;

public final class BrowserSession {
    private static final String EMPTY_PAGE = "about:blank";

    private final Listener listener;
    private final CefBrowser browser;
    private final Runnable finishClosing;
    private boolean closing;
    private boolean ready;

    public BrowserSession(CefApp app, Listener listener) {
        this(app, listener, OS.isMacintosh(), System::exit);
    }

    BrowserSession(CefApp app, Listener listener, boolean macintosh, IntConsumer exitProcess) {
        this.listener = listener;
        this.finishClosing = macintosh ? () -> exitProcess.accept(0) : app::dispose;
        CefClient client = app.createClient();
        registerHandlers(client);
        if (macintosh) {
            client.addContextMenuHandler(new BrowserContextMenu());
        }
        browser = client.createBrowser(EMPTY_PAGE, false, false);
    }

    public Component component() {
        return browser.getUIComponent();
    }

    public boolean isClosing() {
        return closing;
    }

    public void load(String url) {
        if (EMPTY_PAGE.equals(browser.getURL())) {
            String quotedUrl = new JsonPrimitive(url).toString();
            String replaceLocation = "window.location.replace(" + quotedUrl + ");";
            browser.executeJavaScript(replaceLocation, EMPTY_PAGE, 0);
        } else {
            browser.loadURL(url);
        }
    }

    public void goBack() {
        if (!closing && browser.canGoBack()) {
            browser.goBack();
        }
    }

    public void goForward() {
        if (!closing && browser.canGoForward()) {
            browser.goForward();
        }
    }

    public void reload() {
        if (!closing) {
            browser.reload();
        }
    }

    public void close() {
        if (closing) {
            return;
        }
        closing = true;
        browser.setCloseAllowed();
        browser.close(true);
    }

    private void registerHandlers(CefClient client) {
        registerLifeSpanHandler(client);
        registerAddressHandler(client);
        registerLoadHandler(client);
    }

    private void registerLifeSpanHandler(CefClient client) {
        client.addLifeSpanHandler(new CefLifeSpanHandlerAdapter() {
            @Override
            public void onBeforeClose(CefBrowser source) {
                if (source == browser) {
                    SwingUtilities.invokeLater(() -> {
                        listener.onClosed();
                        finishClosing.run();
                    });
                }
            }

            @Override
            public boolean onBeforePopup(CefBrowser source, CefFrame frame, String url, String target) {
                if (url != null && !url.isBlank()) {
                    SwingUtilities.invokeLater(() -> listener.onPopup(url));
                }
                return true;
            }
        });
    }

    private void registerAddressHandler(CefClient client) {
        client.addDisplayHandler(new CefDisplayHandlerAdapter() {
            @Override
            public void onAddressChange(CefBrowser source, CefFrame frame, String url) {
                if (frame.isMain() && !EMPTY_PAGE.equals(url)) {
                    boolean canGoBack = source.canGoBack();
                    boolean canGoForward = source.canGoForward();
                    SwingUtilities.invokeLater(() -> {
                        listener.onAddressChanged(url);
                        listener.onNavigationStateChanged(canGoBack, canGoForward);
                    });
                }
            }
        });
    }

    private void registerLoadHandler(CefClient client) {
        client.addLoadHandler(new CefLoadHandlerAdapter() {
            @Override
            public void onLoadingStateChange(CefBrowser source, boolean loading, boolean canGoBack,
                                             boolean canGoForward) {
                SwingUtilities.invokeLater(() -> listener.onNavigationStateChanged(canGoBack, canGoForward));
            }

            @Override
            public void onLoadStart(CefBrowser source, CefFrame frame, CefRequest.TransitionType type) {
                if (frame.isMain() && !EMPTY_PAGE.equals(frame.getURL())) {
                    SwingUtilities.invokeLater(listener::onLoadStarted);
                }
            }

            @Override
            public void onLoadEnd(CefBrowser source, CefFrame frame, int code) {
                if (!frame.isMain()) {
                    return;
                }
                if (!ready) {
                    ready = true;
                    CefDevToolsClient devTools = source.getDevToolsClient();
                    SwingUtilities.invokeLater(() -> listener.onReady(devTools));
                }
                String url = frame.getURL();
                if (!EMPTY_PAGE.equals(url)) {
                    SwingUtilities.invokeLater(() -> listener.onLoadFinished(url, code));
                }
            }

            @Override
            public void onLoadError(CefBrowser source, CefFrame frame, ErrorCode code, String message, String url) {
                if (frame.isMain() && code != ErrorCode.ERR_ABORTED
                        && code != ErrorCode.ERR_HTTP_RESPONSE_CODE_FAILURE) {
                    SwingUtilities.invokeLater(() -> listener.onLoadFailed(url, message));
                }
            }
        });
    }

    public interface Listener {
        void onReady(CefDevToolsClient tools);

        void onClosed();

        void onPopup(String url);

        void onAddressChanged(String url);

        void onNavigationStateChanged(boolean canGoBack, boolean canGoForward);

        void onLoadStarted();

        void onLoadFinished(String url, int code);

        void onLoadFailed(String url, String message);
    }
}
