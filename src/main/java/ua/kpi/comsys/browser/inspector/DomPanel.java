package ua.kpi.comsys.browser.inspector;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

import com.google.gson.JsonObject;
import ua.kpi.comsys.browser.engine.DevTools;

final class DomPanel extends JPanel {
    private final DefaultTreeModel treeModel = new DefaultTreeModel(new DefaultMutableTreeNode("HTML"));
    private final JTree tree = new JTree(treeModel);
    private final JTextArea nodeDetails = new JTextArea();
    private final JButton refresh = new JButton("Оновити дерево");
    private final JToggleButton pickElement = new JToggleButton("Вибрати елемент");
    private DevTools tools;
    private long documentRevision;
    private long pickerRevision;
    private boolean pickerReady;
    private boolean pageAvailable;

    DomPanel() {
        super(new BorderLayout());
        nodeDetails.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        nodeDetails.setEditable(false);
        refresh.setEnabled(false);
        refresh.addActionListener(event -> refreshDocument());
        pickElement.setEnabled(false);
        pickElement.setToolTipText("Вибрати елемент клацанням на вебсторінці");
        pickElement.addActionListener(event -> setPicking(pickElement.isSelected()));

        configureTree();
        JPanel controls = new JPanel(new GridLayout(1, 2, 4, 0));
        controls.add(refresh);
        controls.add(pickElement);
        add(controls, BorderLayout.NORTH);
        JSplitPane content = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(tree), new JScrollPane(nodeDetails));
        content.setResizeWeight(0.55);
        add(content, BorderLayout.CENTER);
    }

    private void configureTree() {
        tree.getAccessibleContext().setAccessibleName("Дерево HTML");
        var renderer = new DefaultTreeCellRenderer();
        renderer.putClientProperty("html.disable", true);
        tree.setCellRenderer(renderer);
        tree.addTreeSelectionListener(event -> {
            var node = (DefaultMutableTreeNode) tree.getLastSelectedPathComponent();
            nodeDetails.setText(node != null && node.getUserObject() instanceof DomNode dom ? dom.details() : "");
        });
    }

    void attach(DevTools devTools) {
        tools = devTools;
        refresh.setEnabled(true);
        preparePicker();
    }

    void clearDocument() {
        setPageAvailable(false);
        documentRevision++;
        treeModel.setRoot(new DefaultMutableTreeNode("HTML"));
        nodeDetails.setText("");
    }

    void setPageAvailable(boolean available) {
        pageAvailable = available;
        if (!available) {
            cancelPicking();
        }
        pickElement.setEnabled(pickerReady && available);
    }

    void refreshDocument() {
        refreshDocument(null);
    }

    private void refreshDocument(Integer selectedBackendId) {
        if (!refresh.isEnabled()) {
            return;
        }
        long requestedDocument = ++documentRevision;
        JsonObject parameters = new JsonObject();
        parameters.addProperty("depth", -1);
        parameters.addProperty("pierce", true);
        tools.call("DOM.getDocument", parameters)
                .thenApplyAsync(result -> DomNode.tree(result.getAsJsonObject("root")))
                .whenComplete((root, error) -> SwingUtilities.invokeLater(
                        () -> finishRefresh(requestedDocument, selectedBackendId, root, error)));
    }

    private void finishRefresh(long revision, Integer selectedBackendId, DefaultMutableTreeNode root,
                               Throwable error) {
        if (revision != documentRevision) {
            return;
        }
        if (error != null) {
            nodeDetails.setText("Не вдалося отримати структуру HTML.");
            return;
        }
        showDocument(root);
        if (selectedBackendId != null) {
            selectNode(root, selectedBackendId);
        }
    }

    private void showDocument(DefaultMutableTreeNode root) {
        treeModel.setRoot(root);
        var document = new TreePath(root.getPath());
        tree.expandPath(document);
        for (int index = 0; index < root.getChildCount(); index++) {
            var child = root.getChildAt(index);
            if (!child.isLeaf()) {
                tree.expandPath(document.pathByAddingChild(child));
                break;
            }
        }
    }

    private void preparePicker() {
        tools.call("DOM.enable")
                .thenCompose(ignored -> tools.call("Overlay.enable"))
                .whenComplete((result, error) -> SwingUtilities.invokeLater(() -> {
                    pickerReady = error == null;
                    pickElement.setEnabled(pickerReady && pageAvailable);
                    if (error != null) {
                        pickElement.setToolTipText("Рушій не підтримує вибір елемента зі сторінки.");
                    }
                }));
    }

    private void setPicking(boolean active) {
        pickElement.setSelected(active);
        pickElement.setText(active ? "Скасувати вибір" : "Вибрати елемент");
        long requestedPickerMode = ++pickerRevision;
        JsonObject parameters = new JsonObject();
        parameters.addProperty("mode", active ? "searchForNode" : "none");
        JsonObject highlight = new JsonObject();
        if (active) {
            JsonObject color = new JsonObject();
            color.addProperty("r", 85);
            color.addProperty("g", 143);
            color.addProperty("b", 110);
            color.addProperty("a", 0.3);
            highlight.add("contentColor", color);
        }
        parameters.add("highlightConfig", highlight);
        tools.call("Overlay.setInspectMode", parameters)
                .whenComplete((result, error) -> SwingUtilities.invokeLater(
                        () -> finishPickerChange(requestedPickerMode, active, error)));
    }

    private void finishPickerChange(long revision, boolean active, Throwable error) {
        if (error != null && revision == pickerRevision) {
            if (active) {
                cancelPicking();
            }
            nodeDetails.setText("Не вдалося змінити режим вибору елемента.");
        }
    }

    void cancelPicking() {
        if (pickElement.isSelected()) {
            setPicking(false);
        }
    }

    void inspectNode(int backendId) {
        if (pickElement.isSelected()) {
            cancelPicking();
            refreshDocument(backendId);
        }
    }

    private void selectNode(DefaultMutableTreeNode root, int backendId) {
        var path = DomNode.pathTo(root, backendId);
        if (path == null) {
            nodeDetails.setText("Елемент не знайдено в поточному дереві HTML.");
        } else {
            tree.setSelectionPath(path);
            tree.scrollPathToVisible(path);
        }
    }
}
