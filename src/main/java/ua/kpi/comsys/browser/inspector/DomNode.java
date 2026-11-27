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
    static DefaultMutableTreeNode tree(JsonObject element) {
        var result = new DefaultMutableTreeNode(readNode(element));
        appendChildren(result, element.getAsJsonArray("shadowRoots"));
        if (element.has("contentDocument")) {
            result.add(tree(element.getAsJsonObject("contentDocument")));
        }
        appendChildren(result, element.getAsJsonArray("children"));
        return result;
    }

    private static DomNode readNode(JsonObject element) {
        String name = DevTools.text(element, "nodeName").toLowerCase(Locale.ROOT);
        JsonArray attributes = element.getAsJsonArray("attributes");
        String label = name.startsWith("#") ? name : "<" + name + ">";
        if (element.get("nodeType").getAsInt() == Node.DOCUMENT_TYPE_NODE) {
            label = "<!doctype " + name + ">";
        }
        StringBuilder details = new StringBuilder(label);
        if (attributes != null) {
            for (int index = 0; index + 1 < attributes.size(); index += 2) {
                String key = attributes.get(index).getAsString();
                String value = attributes.get(index + 1).getAsString();
                details.append('\n').append(key).append(" = ").append(value);
                if ("id".equals(key) && !value.isBlank()) {
                    label += " #" + value;
                }
            }
        }
        String value = DevTools.text(element, "nodeValue");
        if (!value.isBlank()) {
            details.append("\n\n").append(value);
        }

        int backendId = element.get("backendNodeId").getAsInt();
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
