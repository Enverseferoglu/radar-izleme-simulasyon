import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

public class EventLogPanel extends JPanel {
    private static final int MAX_ENTRIES = 100;
    private final JTextArea textArea = new JTextArea();
    private final List<EventLogEntry> entries = new ArrayList<>();
    private int lastRenderedCount = -1;

    public EventLogPanel() {
        setLayout(new BorderLayout());
        setPreferredSize(new Dimension(280, 180));

        textArea.setEditable(false);
        textArea.setBackground(Color.BLACK);
        textArea.setForeground(new Color(140, 255, 160));
        textArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        textArea.setMargin(new java.awt.Insets(8, 8, 8, 8));
        textArea.setLineWrap(true);
        textArea.setWrapStyleWord(true);

        JScrollPane scroll = new JScrollPane(textArea);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(0, 120, 40)));
        add(scroll, BorderLayout.CENTER);

        refresh();
    }

    public void log(double simTime, String message) {
        entries.add(EventLogEntry.now(simTime, message));
        if (entries.size() > MAX_ENTRIES) {
            entries.remove(0);
        }
        refresh();
    }

    public List<EventLogEntry> getEntries() {
        return List.copyOf(entries);
    }

    public void refresh() {
        if (entries.size() == lastRenderedCount) return;
        lastRenderedCount = entries.size();

        StringBuilder sb = new StringBuilder();
        sb.append("OLAY GÜNLÜĞÜ\n");
        sb.append("--------------------------\n");

        if (entries.isEmpty()) {
            sb.append("Henüz kayıt yok.");
        } else {
            for (int i = entries.size() - 1; i >= 0; i--) {
                sb.append(entries.get(i).formatLine()).append('\n');
            }
        }

        textArea.setText(sb.toString());
        textArea.setCaretPosition(0);
    }
}
