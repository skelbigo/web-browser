package ua.kpi.comsys.browser.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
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
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import org.cef.CefApp;
import org.cef.browser.CefDevToolsClient;
import ua.kpi.comsys.browser.engine.BrowserSession;
import ua.kpi.comsys.browser.inspector.PageInspector;

public final class BrowserWindow implements BrowserSession.Listener {
    private static final String PAGE = "page";
    private static final String ERROR = "error";
    private static final Pattern EXPLICIT_SCHEME = Pattern.compile("[A-Za-z][A-Za-z0-9+.-]*:(?![0-9]).*");

    private final JFrame window = new JFrame("Веббраузер");
    private final JTextField address = new JTextField();
    private final JButton back = navigationButton("←", "Назад");
    private final JButton forward = navigationButton("→", "Вперед");
    private final JButton reload = navigationButton("↻", "Перезавантажити");
    private final JButton open = new JButton("Відкрити");
    private final JLabel status = new JLabel("Запуск Chromium…");
    private final CardLayout pageLayout = new CardLayout();
    private final JPanel pagePanel = new JPanel(pageLayout);
    private final JLabel errorTitle = new JLabel("", SwingConstants.CENTER);
    private final JLabel errorMessage = new JLabel("", SwingConstants.CENTER);
    private final PageInspector inspector = new PageInspector(this::navigate);
    private final BrowserSession session;
    private String submittedAddress = "";

    public BrowserWindow(CefApp app) {
        session = new BrowserSession(app, this);
        status.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        window.add(createAddressBar(), BorderLayout.NORTH);
        window.add(createBrowserContent(), BorderLayout.CENTER);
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
        JPanel navigation = new JPanel(new GridLayout(1, 3, 4, 0));
        navigation.add(back);
        navigation.add(forward);
        navigation.add(reload);
        back.addActionListener(event -> navigateWithButton(session::goBack));
        forward.addActionListener(event -> navigateWithButton(session::goForward));
        reload.addActionListener(event -> navigateWithButton(session::reload));

        JPanel addressBar = new JPanel(new BorderLayout(8, 0));
        addressBar.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        address.getAccessibleContext().setAccessibleName("Адреса сайту");
        addressBar.add(navigation, BorderLayout.WEST);
        addressBar.add(address, BorderLayout.CENTER);
        addressBar.add(open, BorderLayout.EAST);
        open.setEnabled(false);
        open.addActionListener(event -> navigate(address.getText()));
        address.addActionListener(event -> open.doClick());
        return addressBar;
    }

    private JSplitPane createBrowserContent() {
        JPanel errorPanel = new JPanel(new BorderLayout(0, 12));
        errorTitle.setFont(errorTitle.getFont().deriveFont(Font.BOLD, 26f));
        errorTitle.setBorder(BorderFactory.createEmptyBorder(48, 8, 0, 8));
        errorPanel.add(errorTitle, BorderLayout.NORTH);
        errorPanel.add(errorMessage, BorderLayout.CENTER);
        pagePanel.add(session.component(), PAGE);
        pagePanel.add(errorPanel, ERROR);
        pagePanel.setMinimumSize(new Dimension(240, 100));

        JSplitPane content = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, pagePanel, inspector.component());
        content.setResizeWeight(0.62);
        content.setOneTouchExpandable(true);
        return content;
    }

    private static JButton navigationButton(String symbol, String label) {
        JButton button = new JButton(symbol);
        button.setToolTipText(label);
        button.getAccessibleContext().setAccessibleName(label);
        button.setEnabled(false);
        return button;
    }

    public void show() {
        window.setVisible(true);
    }

    public void close() {
        SwingUtilities.invokeLater(() -> {
            back.setEnabled(false);
            forward.setEnabled(false);
            reload.setEnabled(false);
            open.setEnabled(false);
            inspector.clearDocument();
            session.close();
        });
    }

    @Override
    public void onReady(CefDevToolsClient tools) {
        if (!session.isClosing()) {
            inspector.attach(tools, () -> {
                if (!session.isClosing()) {
                    open.setEnabled(true);
                    status.setText("Введи адресу сайту");
                }
            });
        }
    }

    @Override
    public void onClosed() {
        window.dispose();
    }

    @Override
    public void onNavigationStateChanged(boolean canGoBack, boolean canGoForward, boolean canReload) {
        if (!session.isClosing()) {
            back.setEnabled(canGoBack);
            forward.setEnabled(canGoForward);
            reload.setEnabled(canReload);
        }
    }

    @Override
    public void onAddressChanged(String url) {
        boolean addressWasEdited = address.isFocusOwner() && !address.getText().equals(submittedAddress);
        if (!session.isClosing() && !addressWasEdited) {
            address.setText(url);
            submittedAddress = url;
        }
    }

    @Override
    public void onLoadStarted() {
        if (!session.isClosing()) {
            pageLayout.show(pagePanel, PAGE);
            status.setText("Завантаження…");
            inspector.clearDocument();
        }
    }

    @Override
    public void onLoadFinished(String url, int httpStatus) {
        if (session.isClosing()) {
            return;
        }
        onAddressChanged(url);
        String explanation = switch (httpStatus) {
            case 404 -> "Сторінку за цією адресою не знайдено.";
            case 502 -> "Сервер отримав некоректну відповідь від іншого сервера.";
            case 503 -> "Сервер тимчасово недоступний. Спробуй пізніше.";
            default -> null;
        };
        if (explanation != null) {
            showError("HTTP " + httpStatus, explanation);
            return;
        }
        pageLayout.show(pagePanel, PAGE);
        status.setText(httpStatus > 0 ? "HTTP " + httpStatus : "Завантаження завершено");
        inspector.setPageAvailable(true);
        inspector.refreshDocument();
    }

    @Override
    public void onLoadFailed(String url, String message) {
        if (!session.isClosing()) {
            onAddressChanged(url);
            showError("Не вдалося відкрити сторінку", message);
        }
    }

    private void showError(String title, String message) {
        inspector.clearDocument();
        errorTitle.setText(title);
        errorMessage.setText(message);
        pageLayout.show(pagePanel, ERROR);
        status.setText(title);
    }

    private void navigateWithButton(Runnable action) {
        submittedAddress = address.getText();
        action.run();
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
        submittedAddress = url;
        onLoadStarted();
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
