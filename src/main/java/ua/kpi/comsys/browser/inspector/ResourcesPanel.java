package ua.kpi.comsys.browser.inspector;

import java.awt.BorderLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;

final class ResourcesPanel extends JPanel {
    private final ResourceTableModel resources = new ResourceTableModel();
    private final JTable table = new JTable(resources);
    private final JLabel resourceInfo = new JLabel("Інспектор ресурсів недоступний");
    private final NetworkMonitor monitor = new NetworkMonitor(resources);

    ResourcesPanel() {
        super(new BorderLayout());
        table.getAccessibleContext().setAccessibleName("Ресурси сторінки");
        table.getColumnModel().getColumn(0).setPreferredWidth(80);
        table.getColumnModel().getColumn(1).setPreferredWidth(45);
        table.getColumnModel().getColumn(2).setPreferredWidth(250);
        resourceInfo.setVisible(false);
        add(resourceInfo, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    void unavailable() {
        resourceInfo.setVisible(true);
    }

    NetworkMonitor monitor() {
        return monitor;
    }
}
