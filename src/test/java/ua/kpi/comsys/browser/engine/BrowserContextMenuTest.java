package ua.kpi.comsys.browser.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static ua.kpi.comsys.browser.testing.SwingTest.onEdt;
import static ua.kpi.comsys.browser.testing.SwingTest.runOnEdt;

import java.awt.GraphicsEnvironment;
import javax.swing.JFrame;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.MenuSelectionManager;

import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.callback.CefContextMenuParams;
import org.cef.callback.CefMenuModel;
import org.cef.callback.CefMenuModel.MenuId;
import org.junit.jupiter.api.Test;

class BrowserContextMenuTest {
    private static final String FRAME_ID = "main";
    private final CefBrowser browser = mock(CefBrowser.class);
    private final CefFrame frame = mock(CefFrame.class);
    private final CefMenuModel model = mock(CefMenuModel.class);
    private final CefContextMenuParams coordinates = mock(CefContextMenuParams.class);
    private final BrowserContextMenu menu = new BrowserContextMenu();

    @Test
    void skipsThePopupIfTheBrowserWasHidden() throws Exception {
        when(browser.getUIComponent()).thenReturn(new JPanel());
        menu.onBeforeContextMenu(browser, frame, coordinates, model);
        runOnEdt(() -> { });
        verify(model).clear();
        verify(browser, never()).canGoForward();
    }

    @Test
    void offersAvailableEditActionsAndBrowserNavigation() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        var page = new JPanel();
        var window = onEdt(() -> {
            var result = new JFrame("Context menu test");
            result.add(page);
            result.setSize(360, 240);
            result.setVisible(true);
            return result;
        });
        try {
            when(browser.getUIComponent()).thenReturn(page);
            when(browser.canGoForward()).thenReturn(true);
            when(frame.getIdentifier()).thenReturn(FRAME_ID);
            when(browser.getFrameByIdentifier(FRAME_ID)).thenReturn(null, frame, frame);
            when(frame.isValid()).thenReturn(false, true);
            when(model.isEnabled(MenuId.MENU_ID_COPY)).thenReturn(true);
            menu.onBeforeContextMenu(browser, frame, coordinates, model);
            var popup = onEdt(BrowserContextMenuTest::currentPopup);
            var copy = (JMenuItem) popup.getComponent(0);
            var back = (JMenuItem) popup.getComponent(2);
            var forward = (JMenuItem) popup.getComponent(3);
            assertEquals("Копіювати", onEdt(copy::getText));
            assertFalse(onEdt(back::isEnabled));
            runOnEdt(() -> {
                copy.doClick(0);
                copy.doClick(0);
                copy.doClick(0);
                forward.doClick(0);
            });
            verify(frame).copy();
            verify(browser).goForward();

            when(model.isEnabled(MenuId.MENU_ID_COPY)).thenReturn(false);
            menu.onBeforeContextMenu(browser, frame, coordinates, model);
            var navigationOnly = onEdt(BrowserContextMenuTest::currentPopup);
            assertEquals(3, onEdt(navigationOnly::getComponentCount));
            runOnEdt(() -> ((JMenuItem) navigationOnly.getComponent(2)).doClick(0));
            verify(browser).reload();
        } finally {
            runOnEdt(() -> {
                MenuSelectionManager.defaultManager().clearSelectedPath();
                window.dispose();
            });
        }
    }

    private static JPopupMenu currentPopup() {
        for (var element : MenuSelectionManager.defaultManager().getSelectedPath()) {
            if (element instanceof JPopupMenu popup) {
                return popup;
            }
        }
        throw new AssertionError("The browser did not show a context menu");
    }
}
