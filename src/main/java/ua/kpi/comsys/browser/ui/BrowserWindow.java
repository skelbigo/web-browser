package ua.kpi.comsys.browser.ui;

import java.awt.BorderLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import org.cef.CefApp;
import ua.kpi.comsys.browser.engine.BrowserSession;

public final class BrowserWindow implements BrowserSession.Listener {
    private static final Pattern EXPLICIT_SCHEME = Pattern.compile("[A-Za-z][A-Za-z0-9+.-]*:(?![0-9]).*");

    private final JFrame window = new JFrame("Веббраузер");
    private final JTextField address = new JTextField();
    private final JButton open = new JButton("Відкрити");
    private final JLabel status = new JLabel("Запуск Chromium…");
    private final BrowserSession session;

    public BrowserWindow(CefApp app) {
        session = new BrowserSession(app, this);
        status.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        window.add(createAddressBar(), BorderLayout.NORTH);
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

    private JPanel createAddressBar() {
        JPanel addressBar = new JPanel(new BorderLayout(8, 0));
        addressBar.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        address.getAccessibleContext().setAccessibleName("Адреса сайту");
        addressBar.add(address, BorderLayout.CENTER);
        addressBar.add(open, BorderLayout.EAST);
        open.setEnabled(false);
        open.addActionListener(event -> navigate(address.getText()));
        address.addActionListener(event -> open.doClick());
        return addressBar;
    }

    public void show() {
        window.setVisible(true);
    }

    public void close() {
        SwingUtilities.invokeLater(() -> {
            open.setEnabled(false);
            session.close();
        });
    }

    @Override
    public void onReady() {
        if (!session.isClosing()) {
            open.setEnabled(true);
            status.setText("Введи адресу сайту");
        }
    }

    @Override
    public void onClosed() {
        window.dispose();
    }

    private void navigate(String input) {
        if (session.isClosing()) {
            return;
        }
        String url;
        try {
            url = normalizeAddress(input);
        } catch (IllegalArgumentException error) {
            status.setText("Введи коректну адресу HTTP або HTTPS.");
            return;
        }
        address.setText(url);
        status.setText("");
        session.load(url);
    }

    static String normalizeAddress(String input) {
        String address = input.strip();
        boolean hasExplicitScheme = address.contains("://") || EXPLICIT_SCHEME.matcher(address).matches();
        String addressWithScheme = hasExplicitScheme ? address : "https://" + address;
        URI uri = URI.create(addressWithScheme);
        String scheme = uri.getScheme();
        if (scheme == null || uri.getHost() == null || uri.getUserInfo() != null) {
            throw new IllegalArgumentException("Адреса має містити ім’я сервера.");
        }
        return switch (scheme.toLowerCase(Locale.ROOT)) {
            case "http", "https" -> uri.toASCIIString();
            default -> throw new IllegalArgumentException("Підтримуються HTTP і HTTPS.");
        };
    }
}
