package ua.kpi.comsys.browser.inspector;

import java.awt.BorderLayout;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import ua.kpi.comsys.browser.engine.DevTools;

final class ResourcesPanel extends JPanel {
    private final ResourceTableModel resources = new ResourceTableModel();
    private final JTable table = new JTable(resources);
    private final JLabel resourceInfo = new JLabel("Вибери ресурс");
    private final JTextArea resourceText = new JTextArea();
    private final NetworkMonitor monitor = new NetworkMonitor(resources);
    private ResourcePreviewService previewService;
    private long previewRevision;

    ResourcesPanel() {
        super(new BorderLayout());
        configureTable();
        resourceText.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        resourceText.setEditable(false);
        resourceInfo.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

        JPanel preview = new JPanel(new BorderLayout());
        preview.add(resourceInfo, BorderLayout.NORTH);
        preview.add(new JScrollPane(resourceText), BorderLayout.CENTER);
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
        resourceInfo.setText(resource == null ? "Вибери ресурс" : resource.description());
        resourceInfo.setToolTipText(resource == null ? null : resource.url);
        resourceText.setText("");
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
        if (!resource.isText() || resource.redirected) {
            resourceText.setText("Попередній перегляд доступний для CSS і JavaScript.");
            return;
        }
        if (previewService == null) {
            resourceText.setText("Інспектор ресурсів недоступний");
            return;
        }
        resourceText.setText("Отримання вмісту…");
        previewService.preview(resource).whenComplete((text, error) -> SwingUtilities.invokeLater(() -> {
            if (requestedPreview == previewRevision && resource == selectedResource()) {
                resourceText.setText(error == null ? text : "Chromium не зберіг вміст цього ресурсу для перегляду.");
                resourceText.setCaretPosition(0);
            }
        }));
    }
}
