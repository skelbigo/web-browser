package ua.kpi.comsys.browser.inspector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import javax.swing.tree.DefaultMutableTreeNode;

import org.junit.jupiter.api.Test;
import ua.kpi.comsys.browser.engine.DevTools;

class DomNodeTest {
    @Test
    void buildsTheDocumentIncludingShadowRootsAndEmbeddedDocuments() {
        var root = DomNode.tree(DevTools.object("""
                {"nodeName":"#document","nodeType":9,"backendNodeId":1,"children":[
                  {"nodeName":"HTML","nodeType":10,"backendNodeId":2},
                  {"nodeName":"MAIN","nodeType":1,"backendNodeId":3,
                   "attributes":["id","demo","class","wide"],
                   "shadowRoots":[{"nodeName":"#document-fragment","nodeType":11,"backendNodeId":4}],
                   "contentDocument":{"nodeName":"#document","nodeType":9,"backendNodeId":5},
                   "children":[{"nodeName":"#text","nodeType":3,"backendNodeId":6,"nodeValue":"Hello"}]}
                ]}
                """));

        assertEquals("#document", root.toString());
        assertEquals("<!doctype html>", root.getChildAt(0).toString());
        var main = (DefaultMutableTreeNode) root.getChildAt(1);
        assertEquals("<main> #demo", main.toString());
        assertEquals("<main>\nid = demo\nclass = wide", ((DomNode) main.getUserObject()).details());
        assertEquals("#document-fragment", main.getChildAt(0).toString());
        assertEquals("#document", main.getChildAt(1).toString());
        var textPath = DomNode.pathTo(root, 6);
        assertNotNull(textPath);
        var text = (DefaultMutableTreeNode) textPath.getLastPathComponent();
        assertEquals("#text\n\nHello", ((DomNode) text.getUserObject()).details());
        assertNull(DomNode.pathTo(new DefaultMutableTreeNode("HTML"), 6));
    }

    @Test
    void missingOrBlankAttributesDoNotChangeTheLabel() {
        var node = DomNode.tree(DevTools.object("""
                {"nodeName":"ARTICLE","nodeType":1,"backendNodeId":10,
                 "attributes":["id"," ","incomplete"],"nodeValue":null}
                """));
        assertEquals("<article>", node.toString());
        assertEquals("<article>\nid =  ", ((DomNode) node.getUserObject()).details());
    }
}
