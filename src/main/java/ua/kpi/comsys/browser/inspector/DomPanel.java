package ua.kpi.comsys.browser.inspector;

import java.awt.BorderLayout;
import java.awt.Font;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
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
    private DevTools tools;
    private long documentRevision;
    private boolean pageAvailable;

    DomPanel() {
        super(new BorderLayout());
        nodeDetails.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        nodeDetails.setEditable(false);
        refresh.setEnabled(false);
        refresh.addActionListener(event -> refreshDocument());

        configureTree();
        add(refresh, BorderLayout.NORTH);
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
        refresh.setEnabled(pageAvailable);
    }

    void clearDocument() {
        setPageAvailable(false);
        documentRevision++;
        treeModel.setRoot(new DefaultMutableTreeNode("HTML"));
        nodeDetails.setText("");
    }

    void setPageAvailable(boolean available) {
        pageAvailable = available;
        refresh.setEnabled(available && tools != null);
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
                        nodeDetails.setText("Не вдалося отримати структуру HTML.");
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
