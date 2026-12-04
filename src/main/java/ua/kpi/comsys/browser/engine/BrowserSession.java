package ua.kpi.comsys.browser.engine;

import java.awt.Component;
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

    private final CefBrowser browser;
    private boolean closing;
    private boolean ready;
    private boolean mainFrameLoadFailed;

    public BrowserSession(CefApp app, Listener listener) {
        CefClient client = app.createClient();
        client.addLoadHandler(new CefLoadHandlerAdapter() {
            @Override
            public void onLoadingStateChange(CefBrowser source, boolean loading, boolean canGoBack,
                                             boolean canGoForward) {
                String url = source.getURL();
                boolean canReload = hasPageAddress(url);
                SwingUtilities.invokeLater(() -> listener.onNavigationStateChanged(canGoBack, canGoForward,
                        canReload));
            }

            @Override
            public void onLoadStart(CefBrowser source, CefFrame frame, CefRequest.TransitionType type) {
                if (frame.isMain() && hasPageAddress(frame.getURL())) {
                    mainFrameLoadFailed = false;
                    SwingUtilities.invokeLater(listener::onLoadStarted);
                }
            }

            @Override
            public void onLoadEnd(CefBrowser source, CefFrame frame, int status) {
                if (!frame.isMain()) {
                    return;
                }
                if (!ready) {
                    ready = true;
                    var tools = source.getDevToolsClient();
                    SwingUtilities.invokeLater(() -> listener.onReady(tools));
                }
                String url = frame.getURL();
                if (!mainFrameLoadFailed && hasPageAddress(url)) {
                    SwingUtilities.invokeLater(() -> listener.onLoadFinished(url, status));
                }
            }

            @Override
            public void onLoadError(CefBrowser source, CefFrame frame, ErrorCode code, String message, String url) {
                if (frame.isMain() && hasPageAddress(url) && code != ErrorCode.ERR_ABORTED
                        && code != ErrorCode.ERR_HTTP_RESPONSE_CODE_FAILURE) {
                    mainFrameLoadFailed = true;
                    SwingUtilities.invokeLater(() -> listener.onLoadFailed(url, message));
                }
            }
        });
        client.addLifeSpanHandler(new CefLifeSpanHandlerAdapter() {
            @Override
            public void onBeforeClose(CefBrowser source) {
                if (source == browser) {
                    SwingUtilities.invokeLater(() -> {
                        listener.onClosed();
                        if (OS.isMacintosh()) {
                            System.exit(0);
                        } else {
                            app.dispose();
                        }
                    });
                }
            }
        });
        client.addDisplayHandler(new CefDisplayHandlerAdapter() {
            @Override
            public void onAddressChange(CefBrowser source, CefFrame frame, String url) {
                if (frame.isMain() && hasPageAddress(url)) {
                    SwingUtilities.invokeLater(() -> listener.onAddressChanged(url));
                }
            }
        });
        if (OS.isMacintosh()) {
            client.addContextMenuHandler(new BrowserContextMenu());
        }
        browser = client.createBrowser(EMPTY_PAGE, false, false);
    }

    private static boolean hasPageAddress(String url) {
        return url != null && !url.isBlank() && !EMPTY_PAGE.equals(url) && !url.startsWith("chrome-error:");
    }

    public Component component() {
        return browser.getUIComponent();
    }

    public boolean isClosing() {
        return closing;
    }

    public void load(String url) {
        if (EMPTY_PAGE.equals(browser.getURL())) {
            browser.executeJavaScript("window.location.replace(" + new JsonPrimitive(url) + ");", EMPTY_PAGE, 0);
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
        if (!closing && !EMPTY_PAGE.equals(browser.getURL())) {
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

    public interface Listener {
        void onReady(CefDevToolsClient tools);

        void onClosed();

        void onNavigationStateChanged(boolean canGoBack, boolean canGoForward, boolean canReload);

        void onAddressChanged(String url);

        void onLoadStarted();

        void onLoadFinished(String url, int httpStatus);

        void onLoadFailed(String url, String message);
    }
}
