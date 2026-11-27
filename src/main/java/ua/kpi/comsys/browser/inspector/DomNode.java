package ua.kpi.comsys.browser.inspector;

import java.util.Locale;
import javax.swing.tree.DefaultMutableTreeNode;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.w3c.dom.Node;
import ua.kpi.comsys.browser.engine.DevTools;

record DomNode(String label) {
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
        String label = name.startsWith("#") ? name : "<" + name + ">";
        if (element.get("nodeType").getAsInt() == Node.DOCUMENT_TYPE_NODE) {
            label = "<!doctype " + name + ">";
        }
        return new DomNode(label);
    }

    private static void appendChildren(DefaultMutableTreeNode parent, JsonArray children) {
        if (children != null) {
            for (JsonElement child : children) {
                parent.add(tree(child.getAsJsonObject()));
            }
        }
    }

    @Override
    public String toString() {
        return label;
    }
}
