package ua.kpi.comsys.browser.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static ua.kpi.comsys.browser.testing.SwingTest.find;
import static ua.kpi.comsys.browser.testing.SwingTest.onEdt;
import static ua.kpi.comsys.browser.testing.SwingTest.runOnEdt;

import java.awt.Component;
import java.awt.DefaultKeyboardFocusManager;
import java.awt.GraphicsEnvironment;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefDevToolsClient;
import org.junit.jupiter.api.Test;

class BrowserWindowTest {
    private static final String PAGE = "https://example.test/";

    @Test
    void normalizesWebAddressesAndRejectsUnsupportedSchemesAndCredentials() {
        assertEquals(PAGE, BrowserWindow.normalizeAddress(" example.test/ "));
        assertEquals("http://127.0.0.1:8765/", BrowserWindow.normalizeAddress("http://127.0.0.1:8765/"));
        assertEquals("https://localhost:8765/", BrowserWindow.normalizeAddress("localhost:8765/"));
        assertEquals("HTTPS://example.test/caf%C3%A9", BrowserWindow.normalizeAddress("HTTPS://example.test/café"));
        for (String invalid : new String[]{"", "https://", "ftp://example.test/", "/path://host",
                                           "mailto:test@example.test",
                                           "https://name@example.test", "http://bad host/"}) {
            assertThrows(IllegalArgumentException.class, () -> BrowserWindow.normalizeAddress(invalid), invalid);
        }
    }

    @Test
    void navigatesFromTheAddressBarAndShowsStatusCodesAndErrors() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        var app = mock(CefApp.class);
        var client = mock(CefClient.class);
        var browser = mock(CefBrowser.class);
        when(app.createClient()).thenReturn(client);
        when(client.createBrowser("about:blank", false, false)).thenReturn(browser);
        when(browser.getUIComponent()).thenReturn(new JPanel());
        when(browser.getURL()).thenReturn(PAGE);
        when(browser.canGoBack()).thenReturn(true);
        when(browser.canGoForward()).thenReturn(true);
        var existingWindows = Set.of(Window.getWindows());
        var window = onEdt(() -> new BrowserWindow(app));
        try {
            var frame = onEdt(() -> {
                for (Window candidate : Window.getWindows()) {
                    if (candidate instanceof JFrame jFrame && !existingWindows.contains(jFrame)
                            && "Веббраузер з інспектором".equals(jFrame.getTitle())) {
                        return jFrame;
                    }
                }
                throw new AssertionError("Browser frame not found");
            });
            var address = onEdt(() -> find(frame, JTextField.class));
            var open = onEdt(() -> find(frame, JButton.class, button -> "Відкрити".equals(button.getText())));
            var back = onEdt(() -> find(frame, JButton.class, button -> "Назад".equals(button.getToolTipText())));
            var forward = onEdt(() -> find(frame, JButton.class, button -> "Вперед".equals(button.getToolTipText())));
            var reload = onEdt(() -> find(frame, JButton.class,
                    button -> "Перезавантажити".equals(button.getToolTipText())));
            var status = onEdt(() -> find(frame, JLabel.class, label -> "Запуск браузера…".equals(label.getText())));
            assertFalse(onEdt(open::isEnabled));

            runOnEdt(() -> window.onReady(null));
            assertTrue(onEdt(open::isEnabled));
            runOnEdt(() -> {
                address.setText("ftp://example.test/");
                address.postActionEvent();
            });
            assertEquals("Введи коректну адресу HTTP або HTTPS.", onEdt(status::getText));

            runOnEdt(() -> {
                address.setText("example.test/");
                address.postActionEvent();
                window.onLoadStarted();
            });
            assertEquals("Завантаження…", onEdt(status::getText));
            verify(browser).loadURL(PAGE);

            runOnEdt(() -> window.onLoadFinished(PAGE + "redirected", 200));
            assertEquals(PAGE + "redirected", onEdt(address::getText));
            assertEquals("HTTP 200", onEdt(status::getText));
            runOnEdt(() -> checkAddressEditing(window, address));
            runOnEdt(() -> {
                window.onNavigationStateChanged(true, true);
                back.doClick(0);
                forward.doClick(0);
                reload.doClick(0);
            });
            verify(browser).goBack();
            verify(browser).goForward();
            verify(browser).reload();

            for (int code : new int[]{404, 502, 503}) {
                runOnEdt(() -> window.onLoadFinished(PAGE, code));
                assertEquals("HTTP " + code, onEdt(status::getText));
            }
            runOnEdt(() -> window.onLoadFailed(PAGE, "connection refused"));
            assertEquals("Не вдалося відкрити сторінку", onEdt(status::getText));
            runOnEdt(() -> window.onLoadFinished(PAGE, 0));
            assertEquals("Не вдалося відкрити сторінку", onEdt(status::getText));
            runOnEdt(() -> window.onPopup(PAGE + "popup"));
            verify(browser).loadURL(PAGE + "popup");
            runOnEdt(window::onLoadStarted);
            runOnEdt(() -> window.onLoadFinished(PAGE, 0));
            assertEquals("Завантаження завершено", onEdt(status::getText));

            var tools = mock(CefDevToolsClient.class);
            var pending = new CompletableFuture<String>();
            when(tools.executeDevToolsMethod(anyString(), anyString())).thenReturn(pending);
            runOnEdt(() -> {
                window.onReady(tools);
                frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING));
            });
            pending.completeExceptionally(new IllegalStateException("Browser closing"));
            runOnEdt(() -> { });
            runOnEdt(() -> window.onNavigationStateChanged(true, true));
            runOnEdt(() -> window.onReady(null));
            runOnEdt(() -> window.onPopup(PAGE + "late-popup"));
            runOnEdt(() -> window.onAddressChanged(PAGE));
            assertFalse(onEdt(open::isEnabled));
            assertFalse(onEdt(back::isEnabled));
            assertFalse(onEdt(reload::isEnabled));
        } finally {
            runOnEdt(window::onClosed);
        }
    }

    private static void checkAddressEditing(BrowserWindow window, JTextField address) {
        class TestFocusManager extends DefaultKeyboardFocusManager {
            void focus(Component component) {
                setGlobalFocusOwner(component);
            }
        }

        var previous = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        var focus = new TestFocusManager();
        try {
            KeyboardFocusManager.setCurrentKeyboardFocusManager(focus);
            focus.focus(address);
            window.onAddressChanged(PAGE + "next");
            assertEquals(PAGE + "next", address.getText());
            address.setText("new input");
            window.onAddressChanged(PAGE + "background");
            assertEquals("new input", address.getText());
        } finally {
            focus.focus(null);
            KeyboardFocusManager.setCurrentKeyboardFocusManager(previous);
        }
    }
}
