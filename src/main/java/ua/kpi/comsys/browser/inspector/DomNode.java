package ua.kpi.comsys.browser.inspector;

import java.util.Locale;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.w3c.dom.Node;
import ua.kpi.comsys.browser.engine.DevTools;

record DomNode(int backendId, String label, String details) {
    static DefaultMutableTreeNode tree(JsonObject nodeData) {
        var treeNode = new DefaultMutableTreeNode(readNode(nodeData));
        appendChildren(treeNode, nodeData.getAsJsonArray("shadowRoots"));
        if (nodeData.has("contentDocument")) {
            treeNode.add(tree(nodeData.getAsJsonObject("contentDocument")));
        }
        appendChildren(treeNode, nodeData.getAsJsonArray("children"));
        return treeNode;
    }

    private static DomNode readNode(JsonObject nodeData) {
        String name = DevTools.text(nodeData, "nodeName").toLowerCase(Locale.ROOT);
        JsonArray attributes = nodeData.getAsJsonArray("attributes");
        String label = name.startsWith("#") ? name : "<" + name + ">";
        if (nodeData.get("nodeType").getAsInt() == Node.DOCUMENT_TYPE_NODE) {
            label = "<!doctype " + name + ">";
        }
        StringBuilder details = new StringBuilder(label);
        if (attributes != null) {
            for (int index = 0; index + 1 < attributes.size(); index += 2) {
                String attributeName = attributes.get(index).getAsString();
                String attributeValue = attributes.get(index + 1).getAsString();
                details.append('\n').append(attributeName).append(" = ").append(attributeValue);
                if ("id".equals(attributeName) && !attributeValue.isBlank()) {
                    label += " #" + attributeValue;
                }
            }
        }
        String nodeValue = DevTools.text(nodeData, "nodeValue");
        if (!nodeValue.isBlank()) {
            details.append("\n\n").append(nodeValue);
        }

        int backendId = nodeData.get("backendNodeId").getAsInt();
        return new DomNode(backendId, label, details.toString());
    }

    private static void appendChildren(DefaultMutableTreeNode parent, JsonArray children) {
        if (children != null) {
            for (JsonElement child : children) {
                parent.add(tree(child.getAsJsonObject()));
            }
        }
    }

    static TreePath pathTo(DefaultMutableTreeNode root, int backendId) {
        var nodes = root.breadthFirstEnumeration();
        while (nodes.hasMoreElements()) {
            var node = (DefaultMutableTreeNode) nodes.nextElement();
            if (node.getUserObject() instanceof DomNode dom && dom.backendId() == backendId) {
                return new TreePath(node.getPath());
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return label;
    }
}
