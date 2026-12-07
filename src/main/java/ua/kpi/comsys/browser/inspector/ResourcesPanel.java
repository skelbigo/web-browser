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
import ua.kpi.comsys.browser.storage.InspectionService;

final class ResourcesPanel extends JPanel {
    private static final String TEXT_PREVIEW = "text";
    private static final String IMAGE_PREVIEW = "image";

    private final ResourceTableModel resources = new ResourceTableModel();
    private final JTable table = new JTable(resources);
    private final JButton openResourceButton = new JButton("Відкрити ресурс");
    private final JButton saveInspectionButton = new JButton("Зберегти перевірку");
    private final JLabel inspectionStatus = new JLabel();
    private final JLabel resourceInfo = new JLabel("Вибери ресурс");
    private final CardLayout previewLayout = new CardLayout();
    private final JPanel previewPanel = new JPanel(previewLayout);
    private final JTextArea resourceText = new JTextArea();
    private final JLabel resourceImage = new JLabel("", SwingConstants.CENTER);
    private final NetworkMonitor monitor = new NetworkMonitor(resources, this::documentChanged, this::resourcesChanged);
    private final InspectionService inspections;
    private ResourcePreviewService previewService;
    private boolean savingInspection;
    private long previewRevision;

    ResourcesPanel(Consumer<String> navigate, InspectionService inspections) {
        super(new BorderLayout());
        this.inspections = inspections;
        configureTable();
        JSplitPane content = new JSplitPane(
                JSplitPane.VERTICAL_SPLIT, createResourceList(), createPreviewPanel(navigate));
        content.setResizeWeight(0.55);
        add(content, BorderLayout.CENTER);
    }

    private void configureTable() {
        table.getAccessibleContext().setAccessibleName("Ресурси сторінки");
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                showResource();
            }
        });
        table.getColumnModel().getColumn(0).setPreferredWidth(80);
        table.getColumnModel().getColumn(1).setPreferredWidth(45);
        table.getColumnModel().getColumn(2).setPreferredWidth(250);
    }

    private JPanel createResourceList() {
        saveInspectionButton.setEnabled(false);
        saveInspectionButton.setToolTipText("Зберегти список ресурсів у PostgreSQL");
        saveInspectionButton.addActionListener(event -> saveInspection());
        JPanel inspectionControls = new JPanel(new BorderLayout(6, 0));
        inspectionControls.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        inspectionControls.add(saveInspectionButton, BorderLayout.WEST);
        inspectionControls.add(inspectionStatus, BorderLayout.CENTER);
        JPanel resourceList = new JPanel(new BorderLayout());
        resourceList.add(inspectionControls, BorderLayout.NORTH);
        resourceList.add(new JScrollPane(table), BorderLayout.CENTER);
        return resourceList;
    }

    private JPanel createPreviewPanel(Consumer<String> navigate) {
        resourceText.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        resourceText.setEditable(false);
        openResourceButton.setEnabled(false);
        openResourceButton.addActionListener(event -> {
            NetworkResource resource = selectedResource();
            if (resource != null && resource.canOpen()) {
                navigate.accept(resource.url);
            }
        });

        previewPanel.add(new JScrollPane(resourceText), TEXT_PREVIEW);
        previewPanel.add(new JScrollPane(resourceImage), IMAGE_PREVIEW);
        resourceInfo.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
        JPanel preview = new JPanel(new BorderLayout());
        preview.add(resourceInfo, BorderLayout.NORTH);
        preview.add(previewPanel, BorderLayout.CENTER);
        preview.add(openResourceButton, BorderLayout.SOUTH);
        return preview;
    }

    void attach(DevTools devTools) {
        previewService = new ResourcePreviewService(new DevToolsResponseBodySource(devTools));
    }

    void unavailable() {
        resourceInfo.setText("Інспектор недоступний");
    }

    NetworkMonitor monitor() {
        return monitor;
    }

    private void documentChanged() {
        if (previewService != null) {
            previewService.clear();
        }
        table.clearSelection();
        showResource();
    }

    private void resourcesChanged(NetworkResource updated) {
        if (updated != null && updated == selectedResource()) {
            showResource();
        }
        updateSaveButton();
    }

    private NetworkResource selectedResource() {
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0 || selectedRow >= table.getRowCount()) {
            return null;
        }
        int modelRow = table.convertRowIndexToModel(selectedRow);
        return resources.row(modelRow);
    }

    private void updateSaveButton() {
        saveInspectionButton.setEnabled(!savingInspection && monitor.canSaveInspection());
    }

    private void saveInspection() {
        if (!saveInspectionButton.isEnabled()) {
            return;
        }
        var snapshot = monitor.snapshot();
        if (snapshot == null) {
            return;
        }
        savingInspection = true;
        inspectionStatus.setText("Збереження…");
        inspectionStatus.setToolTipText(null);
        updateSaveButton();
        inspections.save(snapshot).whenComplete((id, error) ->
                SwingUtilities.invokeLater(() -> finishSavingInspection(id, error)));
    }

    private void finishSavingInspection(Long inspectionId, Throwable error) {
        savingInspection = false;
        if (error == null) {
            inspectionStatus.setText("Збережено №" + inspectionId);
        } else {
            inspectionStatus.setText("Помилка збереження");
            Throwable cause = error.getCause();
            inspectionStatus.setToolTipText(cause == null ? error.getMessage() : cause.getMessage());
        }
        updateSaveButton();
    }

    private void showResource() {
        long requestedPreviewRevision = ++previewRevision;
        NetworkResource resource = selectedResource();
        openResourceButton.setEnabled(resource != null && resource.canOpen());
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
        if (!resource.isText() && !resource.isImage()) {
            resourceText.setText("Вибери «Відкрити ресурс», щоб переглянути цей формат.");
            return;
        }
        resourceText.setText("Отримання вмісту…");
        previewService.preview(resource)
                .whenComplete((preview, error) -> SwingUtilities.invokeLater(
                        () -> finishPreview(requestedPreviewRevision, preview, error)));
    }

    private void finishPreview(long revision, ResourcePreview preview, Throwable error) {
        if (revision != previewRevision) {
            return;
        }
        if (error == null) {
            showPreview(preview);
        } else {
            showPreview(new ResourcePreview("Chromium не зберіг вміст цього ресурсу для перегляду.", null));
        }
    }

    private void showPreview(ResourcePreview preview) {
        resourceImage.setIcon(preview.image());
        resourceText.setText(preview.text());
        resourceText.setCaretPosition(0);
        previewLayout.show(previewPanel, preview.image() == null ? TEXT_PREVIEW : IMAGE_PREVIEW);
    }
}
