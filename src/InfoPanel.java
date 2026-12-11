import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

public class InfoPanel extends JPanel {
    private final JTextArea textArea = new JTextArea();

    public InfoPanel() {
        setLayout(new BorderLayout());
        setPreferredSize(new Dimension(280, 0));

        textArea.setEditable(false);
        textArea.setBackground(Color.BLACK);
        textArea.setForeground(new Color(0, 255, 70));
        textArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        textArea.setMargin(new java.awt.Insets(10, 10, 10, 10));

        JScrollPane scroll = new JScrollPane(textArea);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(0, 120, 40)));
        add(scroll, BorderLayout.CENTER);

        showTarget(null);
    }

    // Seçili hedefin bilgilerini yazar (null ise ipucu gösterir)
    public void showTarget(Target t) {
        if (t == null) {
            textArea.setText("HEDEF BİLGİSİ\n\nBir hedef seçmek için\nradar üzerinde hedefe tıkla.");
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("HEDEF BİLGİSİ\n");
        sb.append("--------------------------\n");
        sb.append(String.format("Kimlik   : %s%n", t.getLabel()));
        sb.append(String.format("Durum    : %s%n", t.getStatus()));
        sb.append(String.format("Konum    : (%.1f, %.1f)%n", t.getX(), t.getY()));
        sb.append(String.format("Mesafe   : %.1f%n", t.getDistance()));
        sb.append(String.format("Yön      : %.1f°%n", t.getBearing()));
        sb.append(String.format("Hız      : %.1f%n", t.getSpeed()));
        sb.append(String.format("Rota     : %.1f°%n", t.getHeading()));
        sb.append(String.format("Kat edilen: %.1f%n", t.getDistanceTraveled()));
        sb.append(String.format("Takip süresi: %.1f sn%n", t.getAge()));

        sb.append("\nSON KONUMLAR\n");
        sb.append("--------------------------\n");
        List<TrackPoint> h = t.getHistory();
        for (int i = h.size() - 1; i >= Math.max(0, h.size() - 12); i--) {
            TrackPoint p = h.get(i);
            sb.append(String.format("%5.1f sn (%6.1f, %6.1f)%n", p.time(), p.x(), p.y()));
        }

        textArea.setText(sb.toString());
        textArea.setCaretPosition(0);
    }
}
