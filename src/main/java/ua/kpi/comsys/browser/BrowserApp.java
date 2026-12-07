package ua.kpi.comsys.browser;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntConsumer;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import me.friwi.jcefmaven.CefAppBuilder;
import me.friwi.jcefmaven.CefInitializationException;
import me.friwi.jcefmaven.MavenCefAppHandlerAdapter;
import me.friwi.jcefmaven.UnsupportedPlatformException;
import org.cef.CefApp;
import ua.kpi.comsys.browser.ui.BrowserWindow;

public final class BrowserApp {
    private BrowserApp() {
    }

    public static void main(String[] args) {
        var browserWindow = new AtomicReference<BrowserWindow>();
        CefAppBuilder builder = configureChromium(browserWindow);
        try {
            CefApp app = builder.build();
            SwingUtilities.invokeLater(() -> {
                BrowserWindow window = new BrowserWindow(app);
                browserWindow.set(window);
                window.show();
            });
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        } catch (IOException | UnsupportedPlatformException | CefInitializationException | LinkageError error) {
            System.err.println("Не вдалося запустити Chromium");
            error.printStackTrace(System.err);
            JOptionPane.showMessageDialog(null, "Не вдалося запустити Chromium. Подробиці в журналі запуску.",
                    "Помилка запуску", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static CefAppBuilder configureChromium(AtomicReference<BrowserWindow> browserWindow) {
        CefAppBuilder builder = new CefAppBuilder();
        Path cacheDirectory = Path.of("jcef-bundle", "cache").toAbsolutePath();
        var settings = builder.getCefSettings();
        settings.root_cache_path = cacheDirectory.toString();
        settings.windowless_rendering_enabled = false;
        builder.setAppHandler(lifecycle(browserWindow, System::exit));
        return builder;
    }

    static MavenCefAppHandlerAdapter lifecycle(AtomicReference<BrowserWindow> browserWindow, IntConsumer exitProcess) {
        return new MavenCefAppHandlerAdapter() {
            @Override
            public boolean onBeforeTerminate() {
                BrowserWindow window = browserWindow.get();
                if (window == null) {
                    return false;
                }
                window.close();
                return true;
            }

            @Override
            public void stateHasChanged(CefApp.CefAppState state) {
                if (state == CefApp.CefAppState.TERMINATED) {
                    exitProcess.accept(0);
                }
            }
        };
    }
}
