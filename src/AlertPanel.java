import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

public class AlertPanel extends JPanel {
    private static final int MAX_SHOWN = 15;
    private final JTextArea textArea = new JTextArea();
    private int shownCount = -1;

    public AlertPanel() {
        setLayout(new BorderLayout());
        setPreferredSize(new Dimension(280, 230));

        textArea.setEditable(false);
        textArea.setBackground(Color.BLACK);
        textArea.setForeground(new Color(255, 90, 90));
        textArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        textArea.setMargin(new java.awt.Insets(10, 10, 10, 10));
        textArea.setLineWrap(true);
        textArea.setWrapStyleWord(true);

        JScrollPane scroll = new JScrollPane(textArea);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(140, 30, 30)));
        add(scroll, BorderLayout.CENTER);

        update(List.of());
    }

    // Sadece uyarı sayısı değişmişse yeniden yazar
    public void update(List<Alert> history) {
        if (history.size() == shownCount) return;
        shownCount = history.size();

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("UYARI GEÇMİŞİ (%d)%n", history.size()));
        sb.append("--------------------------\n");

        if (history.isEmpty()) {
            sb.append("Henüz uyarı yok.");
        } else {
            int shown = 0;
            for (int i = history.size() - 1; i >= 0 && shown < MAX_SHOWN; i--, shown++) {
                Alert a = history.get(i);
                sb.append(String.format("%.1f sn | Hedef %03d%n  %s (%s)%n",
                        a.time(), a.targetId(), a.type().getDescription(), a.message()));
            }
        }

        textArea.setText(sb.toString());
        textArea.setCaretPosition(0);
    }
}
