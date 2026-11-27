package ua.kpi.comsys.browser.inspector;

import java.awt.BorderLayout;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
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
    private DevTools tools;
    private long documentRevision;
    private boolean pageAvailable;

    DomPanel() {
        super(new BorderLayout());
        configureTree();
        add(new JScrollPane(tree), BorderLayout.CENTER);
    }

    private void configureTree() {
        tree.getAccessibleContext().setAccessibleName("Дерево HTML");
        var renderer = new DefaultTreeCellRenderer();
        renderer.putClientProperty("html.disable", true);
        tree.setCellRenderer(renderer);
    }

    void attach(DevTools devTools) {
        tools = devTools;
    }

    void clearDocument() {
        setPageAvailable(false);
        documentRevision++;
        treeModel.setRoot(new DefaultMutableTreeNode("HTML"));
    }

    void setPageAvailable(boolean available) {
        pageAvailable = available;
    }

    void refreshDocument() {
        if (tools == null || !pageAvailable) {
            return;
        }
        long requestedDocument = ++documentRevision;
        JsonObject parameters = new JsonObject();
        parameters.addProperty("depth", -1);
        parameters.addProperty("pierce", true);
        tools.call("DOM.getDocument", parameters)
                .thenApplyAsync(result -> DomNode.tree(result.getAsJsonObject("root")))
                .whenComplete((root, error) -> SwingUtilities.invokeLater(() -> {
                    if (requestedDocument != documentRevision) {
                        return;
                    }
                    if (error != null) {
                        treeModel.setRoot(new DefaultMutableTreeNode("Не вдалося отримати структуру HTML."));
                        return;
                    }
                    showDocument(root);
                }));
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
}
