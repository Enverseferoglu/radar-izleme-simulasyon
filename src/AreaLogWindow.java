import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

// Korunan alanlara giriş/çıkışları tablo halinde gösteren ayrı pencere
public class AreaLogWindow extends JFrame {
    private static final Color GREEN = new Color(0, 255, 70);
    private static final Color RED = new Color(255, 90, 90);

    private final AlertSystem alertSystem;
    private final DefaultTableModel model;
    private final JLabel summaryLabel = new JLabel();
    private int lastCount = -1;

    public AreaLogWindow(AlertSystem alertSystem) {
        super("Korunan Alan İhlalleri");
        this.alertSystem = alertSystem;

        model = new DefaultTableModel(new String[] { "Zaman", "Alan", "Hedef", "Olay", "Kalış Süresi" }, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        JTable table = new JTable(model);
        table.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        table.setRowHeight(24);
        table.setBackground(Color.BLACK);
        table.setForeground(GREEN);
        table.setGridColor(new Color(0, 70, 20));
        table.setSelectionBackground(new Color(0, 90, 30));
        table.setSelectionForeground(Color.WHITE);
        table.getTableHeader().setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
        table.getTableHeader().setBackground(new Color(0, 40, 10));
        table.getTableHeader().setForeground(GREEN);
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean selected,
                                                           boolean focus, int row, int col) {
                Component c = super.getTableCellRendererComponent(t, value, selected, focus, row, col);
                boolean entered = "Girdi".equals(t.getValueAt(row, 3));
                c.setBackground(selected ? new Color(0, 90, 30) : Color.BLACK);
                c.setForeground(selected ? Color.WHITE : (entered ? RED : GREEN));
                return c;
            }
        });

        summaryLabel.setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
        summaryLabel.setForeground(GREEN);
        summaryLabel.setBorder(new EmptyBorder(8, 10, 8, 10));
        summaryLabel.setOpaque(true);
        summaryLabel.setBackground(Color.BLACK);

        JScrollPane scroll = new JScrollPane(table);
        scroll.getViewport().setBackground(Color.BLACK);

        setLayout(new BorderLayout());
        add(summaryLabel, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);

        setDefaultCloseOperation(HIDE_ON_CLOSE);
        setSize(640, 420);
        setLocationRelativeTo(null);

        refresh();
        new Timer(500, e -> refresh()).start();
    }

    public void open() {
        refresh();
        setVisible(true);
        toFront();
    }

    // Yeni olay varsa tabloyu yeniler (en yeni kayıt üstte)
    private void refresh() {
        List<AreaEvent> events = new ArrayList<>(alertSystem.getAreaEvents());
        int n = events.size();
        if (n == lastCount) return;
        lastCount = n;

        model.setRowCount(0);
        for (int i = n - 1; i >= 0; i--) {
            AreaEvent e = events.get(i);
            model.addRow(new Object[] {
                Report.formatTime(e.time()),
                e.areaName(),
                String.format("Hedef %03d", e.targetId()),
                e.entered() ? "Girdi" : "Çıktı",
                e.entered() ? "-" : String.format("%.1f sn", e.stayedSeconds())
            });
        }
        updateSummary(events);
    }

    private void updateSummary(List<AreaEvent> events) {
        Map<String, Integer> entries = new LinkedHashMap<>();
        int total = 0;
        for (AreaEvent e : events) {
            if (e.entered()) {
                entries.merge(e.areaName(), 1, Integer::sum);
                total++;
            }
        }

        if (total == 0) {
            summaryLabel.setText("Henüz alan ihlali yok");
            return;
        }

        StringBuilder sb = new StringBuilder("Toplam ihlal: " + total + "  |  ");
        boolean first = true;
        for (Map.Entry<String, Integer> en : entries.entrySet()) {
            if (!first) sb.append("  |  ");
            sb.append(en.getKey()).append(": ").append(en.getValue());
            first = false;
        }
        summaryLabel.setText(sb.toString());
    }
}
