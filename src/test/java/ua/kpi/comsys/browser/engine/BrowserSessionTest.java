package ua.kpi.comsys.browser.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static ua.kpi.comsys.browser.testing.SwingTest.runOnEdt;

import java.util.function.IntConsumer;
import javax.swing.JPanel;

import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefDevToolsClient;
import org.cef.browser.CefFrame;
import org.cef.handler.CefDisplayHandler;
import org.cef.handler.CefLifeSpanHandler;
import org.cef.handler.CefLoadHandler;
import org.cef.handler.CefLoadHandler.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class BrowserSessionTest {
    private static final String EMPTY = "about:blank";
    private static final String PAGE = "https://example.test/";
    private final CefApp app = mock(CefApp.class);
    private final CefClient client = mock(CefClient.class);
    private final CefBrowser browser = mock(CefBrowser.class);
    private final BrowserSession.Listener listener = mock(BrowserSession.Listener.class);
    private final IntConsumer exit = mock(IntConsumer.class);

    @BeforeEach
    void stubBrowser() {
        when(app.createClient()).thenReturn(client);
        when(client.createBrowser(EMPTY, false, false)).thenReturn(browser);
    }

    @Test
    void startsNavigationAndStopsForwardingControlsOnceClosed() throws Exception {
        var page = new JPanel();
        when(browser.getUIComponent()).thenReturn(page);
        var session = new BrowserSession(app, listener, false, exit);
        assertSame(page, session.component());
        assertFalse(session.isClosing());
        verify(client, never()).addContextMenuHandler(any());

        when(browser.getURL()).thenReturn(EMPTY, PAGE);
        session.load(PAGE);
        session.load(PAGE + "next");
        verify(browser).executeJavaScript("window.location.replace(\"https://example.test/\");", EMPTY, 0);
        verify(browser).loadURL(PAGE + "next");

        session.goBack();
        session.goForward();
        verify(browser, never()).goBack();
        verify(browser, never()).goForward();
        when(browser.canGoBack()).thenReturn(true);
        when(browser.canGoForward()).thenReturn(true);
        session.goBack();
        session.goForward();
        session.reload();
        session.close();
        session.close();
        session.goBack();
        session.goForward();
        session.reload();
        assertTrue(session.isClosing());
        var browserCalls = inOrder(browser);
        browserCalls.verify(browser).goBack();
        browserCalls.verify(browser).goForward();
        browserCalls.verify(browser).reload();
        browserCalls.verify(browser).setCloseAllowed();
        browserCalls.verify(browser).close(true);
        browserCalls.verifyNoMoreInteractions();
        var lifecycle = ArgumentCaptor.forClass(CefLifeSpanHandler.class);
        verify(client).addLifeSpanHandler(lifecycle.capture());
        lifecycle.getValue().onBeforeClose(browser);
        runOnEdt(() -> { });
        verify(app).dispose();
        verifyNoInteractions(exit);
    }

    @Test
    void sendsMainFrameEventsAndFiltersAbortedLoadsAndBlankPopups() throws Exception {
        new BrowserSession(app, listener, true, exit);
        verify(client).addContextMenuHandler(any(BrowserContextMenu.class));
        var display = ArgumentCaptor.forClass(CefDisplayHandler.class);
        var loading = ArgumentCaptor.forClass(CefLoadHandler.class);
        var lifecycle = ArgumentCaptor.forClass(CefLifeSpanHandler.class);
        verify(client).addDisplayHandler(display.capture());
        verify(client).addLoadHandler(loading.capture());
        verify(client).addLifeSpanHandler(lifecycle.capture());

        var frame = mock(CefFrame.class);
        var embeddedFrame = mock(CefFrame.class);
        var tools = mock(CefDevToolsClient.class);
        when(frame.isMain()).thenReturn(true);
        when(frame.getURL()).thenReturn(EMPTY);
        when(browser.getDevToolsClient()).thenReturn(tools);
        loading.getValue().onLoadStart(browser, embeddedFrame, null);
        loading.getValue().onLoadStart(browser, frame, null);
        display.getValue().onAddressChange(browser, embeddedFrame, PAGE);
        display.getValue().onAddressChange(browser, frame, EMPTY);
        loading.getValue().onLoadEnd(browser, embeddedFrame, 200);
        lifecycle.getValue().onBeforeClose(mock(CefBrowser.class));
        assertTrue(lifecycle.getValue().onBeforePopup(browser, frame, "", ""));
        assertTrue(lifecycle.getValue().onBeforePopup(browser, frame, null, ""));
        runOnEdt(() -> { });
        verifyNoInteractions(listener, exit);

        loading.getValue().onLoadEnd(browser, frame, 0);
        when(frame.getURL()).thenReturn(PAGE);
        when(browser.canGoBack()).thenReturn(true);
        display.getValue().onAddressChange(browser, frame, PAGE);
        loading.getValue().onLoadStart(browser, frame, null);
        loading.getValue().onLoadingStateChange(browser, false, true, false);
        loading.getValue().onLoadEnd(browser, frame, 200);
        loading.getValue().onLoadError(browser, frame, ErrorCode.ERR_ABORTED, "aborted", PAGE);
        loading.getValue().onLoadError(browser, frame, ErrorCode.ERR_HTTP_RESPONSE_CODE_FAILURE, "HTTP", PAGE);
        loading.getValue().onLoadError(browser, embeddedFrame, ErrorCode.ERR_CONNECTION_REFUSED, "embedded", PAGE);
        loading.getValue().onLoadError(browser, frame, ErrorCode.ERR_CONNECTION_REFUSED, "connection refused", PAGE);
        assertTrue(lifecycle.getValue().onBeforePopup(browser, frame, PAGE, "_blank"));
        lifecycle.getValue().onBeforeClose(browser);
        runOnEdt(() -> { });

        verify(listener).onReady(tools);
        verify(listener).onAddressChanged(PAGE);
        verify(listener).onLoadStarted();
        verify(listener, times(2)).onNavigationStateChanged(true, false);
        verify(listener).onLoadFinished(PAGE, 200);
        verify(listener).onLoadFailed(PAGE, "connection refused");
        verify(listener).onPopup(PAGE);
        var shutdown = inOrder(listener, exit);
        shutdown.verify(listener).onClosed();
        shutdown.verify(exit).accept(0);
    }
}
