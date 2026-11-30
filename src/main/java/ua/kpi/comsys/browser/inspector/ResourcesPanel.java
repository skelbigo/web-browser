package ua.kpi.comsys.browser.inspector;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Font;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import ua.kpi.comsys.browser.engine.DevTools;

final class ResourcesPanel extends JPanel {
    private static final String TEXT_PREVIEW = "text";
    private static final String IMAGE_PREVIEW = "image";

    private final ResourceTableModel resources = new ResourceTableModel();
    private final JTable table = new JTable(resources);
    private final JButton openResource = new JButton("Відкрити ресурс");
    private final JLabel resourceInfo = new JLabel("Вибери ресурс");
    private final JTextArea resourceText = new JTextArea();
    private final JLabel resourceImage = new JLabel("", SwingConstants.CENTER);
    private final CardLayout previewLayout = new CardLayout();
    private final JPanel previewPanel = new JPanel(previewLayout);
    private final NetworkMonitor monitor = new NetworkMonitor(resources);
    private ResourcePreviewService previewService;
    private long previewRevision;

    ResourcesPanel(Consumer<String> navigate) {
        super(new BorderLayout());
        configureTable();
        resourceText.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        resourceText.setEditable(false);
        openResource.setEnabled(false);
        openResource.addActionListener(event -> {
            NetworkResource resource = selectedResource();
            if (resource != null && resource.canOpen()) {
                navigate.accept(resource.url);
            }
        });
        resourceInfo.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

        JPanel preview = new JPanel(new BorderLayout());
        preview.add(resourceInfo, BorderLayout.NORTH);
        previewPanel.add(new JScrollPane(resourceText), TEXT_PREVIEW);
        previewPanel.add(new JScrollPane(resourceImage), IMAGE_PREVIEW);
        preview.add(previewPanel, BorderLayout.CENTER);
        preview.add(openResource, BorderLayout.SOUTH);
        JSplitPane content = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(table), preview);
        content.setResizeWeight(0.55);
        add(content, BorderLayout.CENTER);
    }

    private void configureTable() {
        table.getAccessibleContext().setAccessibleName("Ресурси сторінки");
        table.getColumnModel().getColumn(0).setPreferredWidth(80);
        table.getColumnModel().getColumn(1).setPreferredWidth(45);
        table.getColumnModel().getColumn(2).setPreferredWidth(250);
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                showResource();
            }
        });
        resources.addTableModelListener(event -> {
            int row = table.getSelectedRow();
            if (row >= 0 && row >= event.getFirstRow() && row <= event.getLastRow()) {
                showResource();
            }
        });
    }

    void attach(DevTools tools) {
        previewService = new ResourcePreviewService(tools);
    }

    void unavailable() {
        resourceInfo.setText("Інспектор ресурсів недоступний");
    }

    NetworkMonitor monitor() {
        return monitor;
    }

    private NetworkResource selectedResource() {
        int row = table.getSelectedRow();
        return row >= 0 && row < table.getRowCount() ? resources.row(table.convertRowIndexToModel(row)) : null;
    }

    private void showResource() {
        long requestedPreview = ++previewRevision;
        NetworkResource resource = selectedResource();
        openResource.setEnabled(resource != null && resource.canOpen());
        resourceInfo.setText(resource == null ? "Вибери ресурс" : resource.description());
        resourceInfo.setToolTipText(resource == null ? null : resource.url);
        showPreview(new ResourcePreview("", null));
        if (resource == null) {
            return;
        }
        if (!resource.error.isEmpty()) {
            resourceText.setText("Помилка завантаження. " + resource.error);
            return;
        }
        if (!resource.finished) {
            resourceText.setText("Ресурс завантажується…");
            return;
        }
        if (resource.redirected || (!resource.isText() && !resource.isImage())) {
            resourceText.setText("Попередній перегляд цього ресурсу недоступний.");
            return;
        }
        if (previewService == null) {
            resourceText.setText("Інспектор ресурсів недоступний");
            return;
        }
        resourceText.setText("Отримання вмісту…");
        previewService.preview(resource).whenComplete((result, error) -> SwingUtilities.invokeLater(() -> {
            if (requestedPreview == previewRevision && resource == selectedResource()) {
                showPreview(error == null ? result
                        : new ResourcePreview("Chromium не зберіг вміст цього ресурсу для перегляду.", null));
            }
        }));
    }

    private void showPreview(ResourcePreview result) {
        resourceImage.setIcon(result.image());
        resourceText.setText(result.text());
        resourceText.setCaretPosition(0);
        previewLayout.show(previewPanel, result.image() == null ? TEXT_PREVIEW : IMAGE_PREVIEW);
    }
}
