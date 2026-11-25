package ua.kpi.comsys.browser.engine;

import java.util.EnumSet;
import java.util.function.Consumer;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;

import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.callback.CefContextMenuParams;
import org.cef.callback.CefMenuModel;
import org.cef.callback.CefMenuModel.MenuId;
import org.cef.handler.CefContextMenuHandlerAdapter;

final class BrowserContextMenu extends CefContextMenuHandlerAdapter {
    @Override
    public void onBeforeContextMenu(CefBrowser browser, CefFrame frame, CefContextMenuParams params,
                                    CefMenuModel model) {
        var editCommands = EnumSet.noneOf(EditCommand.class);
        for (var command : EditCommand.values()) {
            if (model.isEnabled(command.id)) {
                editCommands.add(command);
            }
        }

        String frameId = frame.getIdentifier();
        int menuX = params.getXCoord();
        int menuY = params.getYCoord();
        model.clear();
        SwingUtilities.invokeLater(() -> showMenu(browser, frameId, menuX, menuY, editCommands));
    }

    private void showMenu(CefBrowser browser, String frameId, int x, int y, EnumSet<EditCommand> editCommands) {
        var page = browser.getUIComponent();
        if (!page.isShowing()) {
            return;
        }

        var menu = new JPopupMenu();
        menu.setLightWeightPopupEnabled(false);
        for (var command : editCommands) {
            addMenuItem(menu, command.title, true, () -> applyEditCommand(browser, frameId, command));
        }
        if (!editCommands.isEmpty()) {
            menu.addSeparator();
        }
        addMenuItem(menu, "Назад", browser.canGoBack(), browser::goBack);
        addMenuItem(menu, "Вперед", browser.canGoForward(), browser::goForward);
        addMenuItem(menu, "Перезавантажити", true, browser::reload);
        menu.show(page, x, y);
    }

    private static void applyEditCommand(CefBrowser browser, String frameId, EditCommand command) {
        CefFrame frame = browser.getFrameByIdentifier(frameId);
        if (frame != null && frame.isValid()) {
            command.action.accept(frame);
        }
    }

    private static void addMenuItem(JPopupMenu menu, String title, boolean enabled, Runnable action) {
        var item = new JMenuItem(title);
        item.setEnabled(enabled);
        item.addActionListener(event -> action.run());
        menu.add(item);
    }

    private enum EditCommand {
        CUT(MenuId.MENU_ID_CUT, "Вирізати", CefFrame::cut),
        COPY(MenuId.MENU_ID_COPY, "Копіювати", CefFrame::copy),
        PASTE(MenuId.MENU_ID_PASTE, "Вставити", CefFrame::paste),
        SELECT_ALL(MenuId.MENU_ID_SELECT_ALL, "Виділити все", CefFrame::selectAll);

        private final int id;
        private final String title;
        private final Consumer<CefFrame> action;

        EditCommand(int id, String title, Consumer<CefFrame> action) {
            this.id = id;
            this.title = title;
            this.action = action;
        }
    }
}
