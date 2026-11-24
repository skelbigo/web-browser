package ua.kpi.comsys.browser.ui;

import java.awt.BorderLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import org.cef.CefApp;
import ua.kpi.comsys.browser.engine.BrowserSession;

public final class BrowserWindow {
    private final JFrame window = new JFrame("Веббраузер");
    private final JLabel status = new JLabel("Запуск Chromium…");
    private final BrowserSession session;

    public BrowserWindow(CefApp app) {
        session = new BrowserSession(app, () -> status.setText("Chromium готовий"), window::dispose);
        status.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        window.add(session.component(), BorderLayout.CENTER);
        window.add(status, BorderLayout.SOUTH);
        window.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        window.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                close();
            }
        });
        window.setSize(1150, 720);
        window.setLocationRelativeTo(null);
    }

    public void show() {
        window.setVisible(true);
    }

    public void close() {
        SwingUtilities.invokeLater(session::close);
    }
}
