package ua.kpi.comsys.browser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static ua.kpi.comsys.browser.testing.SwingTest.onEdt;
import static ua.kpi.comsys.browser.testing.SwingTest.runOnEdt;

import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntConsumer;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

import me.friwi.jcefmaven.CefAppBuilder;
import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.CefSettings;
import org.cef.browser.CefBrowser;
import org.junit.jupiter.api.Test;
import ua.kpi.comsys.browser.ui.BrowserWindow;

class BrowserAppTest {
    @Test
    void opensTheBrowserWindowAfterInitializingChromium() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        var app = mock(CefApp.class);
        var client = mock(CefClient.class);
        var browser = mock(CefBrowser.class);
        when(app.createClient()).thenReturn(client);
        when(client.createBrowser("about:blank", false, false)).thenReturn(browser);
        when(browser.getUIComponent()).thenReturn(new JPanel());
        var settings = new CefSettings();
        try (var builders = mockConstruction(CefAppBuilder.class, (builder, context) -> {
            when(builder.getCefSettings()).thenReturn(settings);
            when(builder.build()).thenReturn(app);
        })) {
            BrowserApp.main(new String[0]);
            var window = onEdt(() -> Arrays.stream(Frame.getFrames())
                    .filter(frame -> frame.isShowing() && "Веббраузер з інспектором".equals(frame.getTitle()))
                    .findFirst().orElseThrow());
            try {
                assertTrue(Path.of(settings.root_cache_path).endsWith(Path.of("jcef-bundle", "cache")));
                assertFalse(settings.windowless_rendering_enabled);
                assertEquals(1, builders.constructed().size());
            } finally {
                runOnEdt(window::dispose);
            }
        }
    }

    @Test
    void showsAStartupErrorIfChromiumCannotBeInitialized() {
        try (var builders = mockConstruction(CefAppBuilder.class, (builder, context) -> {
            when(builder.getCefSettings()).thenReturn(new CefSettings());
            when(builder.build()).thenThrow(new IOException("Chromium not available"));
        }); var dialogs = mockStatic(JOptionPane.class)) {
            BrowserApp.main(new String[0]);
            assertEquals(1, builders.constructed().size());
            dialogs.verify(() -> JOptionPane.showMessageDialog(null,
                    "Не вдалося запустити Chromium. Подробиці в журналі запуску.",
                    "Помилка запуску", JOptionPane.ERROR_MESSAGE));
        }
    }

    @Test
    void keepsTheInterruptWhenChromiumStartupIsCancelled() {
        try (var builders = mockConstruction(CefAppBuilder.class, (builder, context) -> {
            when(builder.getCefSettings()).thenReturn(new CefSettings());
            when(builder.build()).thenThrow(new InterruptedException("Cancelled"));
        })) {
            try {
                BrowserApp.main(new String[0]);
                assertTrue(Thread.currentThread().isInterrupted());
            } finally {
                Thread.interrupted();
            }
            assertEquals(1, builders.constructed().size());
        }
    }

    @Test
    void closesTheWindowBeforeTerminationAndExitsWhenChromiumIsDone() {
        var activeWindow = new AtomicReference<BrowserWindow>();
        var exit = mock(IntConsumer.class);
        var lifecycle = BrowserApp.lifecycle(activeWindow, exit);
        assertFalse(lifecycle.onBeforeTerminate());
        var window = mock(BrowserWindow.class);
        activeWindow.set(window);
        assertTrue(lifecycle.onBeforeTerminate());
        verify(window).close();
        lifecycle.stateHasChanged(CefApp.CefAppState.INITIALIZED);
        verifyNoInteractions(exit);
        lifecycle.stateHasChanged(CefApp.CefAppState.TERMINATED);
        verify(exit).accept(0);
    }
}
