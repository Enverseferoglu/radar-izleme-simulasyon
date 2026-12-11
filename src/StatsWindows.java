import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.DefaultCaret;

// İstatistik pencerelerini açar: her biri ayrı, canlı güncellenen bir pencere
public class StatsWindows {
    private static final Color GREEN = new Color(0, 255, 70);
    private static final Color GRID = new Color(0, 90, 30);
    private static final int REFRESH_MS = 500;

    private final JFrame owner;
    private final TargetManager manager;
    private final AlertSystem alertSystem;
    private final Simulation simulation;
    private final Report report;
    private final Map<String, JDialog> openWindows = new HashMap<>();

    public StatsWindows(JFrame owner, TargetManager manager,
                        AlertSystem alertSystem, Simulation simulation) {
        this.owner = owner;
        this.manager = manager;
        this.alertSystem = alertSystem;
        this.simulation = simulation;
        this.report = new Report(manager, alertSystem);
    }

    // ---------- Pencereleri açan metotlar ----------

    public void openSummary() {
        open("Özet", SummaryPanel::new, 540, 600);
    }

    public void openDistanceChart() {
        open("Mesafe Grafiği", DistanceChart::new, 720, 460);
    }

    public void openAlertChart() {
        open("Uyarı Grafiği", AlertChart::new, 620, 440);
    }

    public void openHistory() {
        open("Hareket Geçmişi", HistoryPanel::new, 540, 520);
    }

    // ---------- Raporu dosyaya kaydet ----------

    public void saveReport() {
        double elapsed = simulation.getElapsedSeconds();
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Raporu Kaydet");
        chooser.setFileFilter(new FileNameExtensionFilter("Metin dosyası (*.txt)", "txt"));
        chooser.setSelectedFile(new File("radar_raporu_" + stamp + ".txt"));

        if (chooser.showSaveDialog(owner) != JFileChooser.APPROVE_OPTION) return;

        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase().endsWith(".txt")) {
            file = new File(file.getPath() + ".txt");
        }

        try {
            report.saveToFile(file.toPath(), elapsed);
            JOptionPane.showMessageDialog(owner, "Rapor kaydedildi:\n" + file.getAbsolutePath());
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(owner,
                    "Rapor kaydedilemedi:\n" + ex.getMessage(),
                    "Hata", JOptionPane.ERROR_MESSAGE);
        }
    }

    // ---------- Ortak pencere mantığı ----------

    // Güncellenebilen panel: her pencerenin içeriği
    private abstract static class LivePanel extends JPanel {
        abstract void refresh();
    }

    private void open(String title, Supplier<LivePanel> factory, int width, int height) {
        JDialog existing = openWindows.get(title);
        if (existing != null) {
            existing.toFront(); // Zaten açıksa yenisini açma, öne getir
            return;
        }

        LivePanel panel = factory.get();

        JDialog dialog = new JDialog(owner, title, false); // false: modal değil
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.add(panel);
        dialog.setSize(width, height);
        int offset = 30 * openWindows.size();
        dialog.setLocation(owner.getX() + 80 + offset, owner.getY() + 80 + offset);

        Timer timer = new Timer(REFRESH_MS, e -> panel.refresh());
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                timer.stop();
                openWindows.remove(title);
            }
        });

        openWindows.put(title, dialog);
        panel.refresh();
        timer.start();
        dialog.setVisible(true);
    }

    // ---------- Pencere 1: Özet ----------

    private class SummaryPanel extends LivePanel {
        private final JTextArea area = new JTextArea();
        private final JScrollPane scroll = new JScrollPane(area);

        SummaryPanel() {
            setLayout(new BorderLayout());
            area.setEditable(false);
            area.setBackground(Color.BLACK);
            area.setForeground(GREEN);
            area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
            area.setMargin(new java.awt.Insets(10, 10, 10, 10));
            // Yenilenirken kaydırma konumu başa/sona atlamasın
            ((DefaultCaret) area.getCaret()).setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
            add(scroll, BorderLayout.CENTER);
        }

        @Override
        void refresh() {
            int scrollPos = scroll.getVerticalScrollBar().getValue();
            area.setText(report.generate(simulation.getElapsedSeconds(), false));
            SwingUtilities.invokeLater(() -> scroll.getVerticalScrollBar().setValue(scrollPos));
        }
    }

    // ---------- Pencere 2: Mesafe grafiği (çizgi) ----------

    private class DistanceChart extends LivePanel {
        DistanceChart() {
            setBackground(Color.BLACK);
        }

        @Override
        void refresh() {
            repaint();
        }

        private int xOf(double time, double minTime, double span, int left, int w) {
            return left + Math.min(w, Math.max(0, (int) ((time - minTime) / span * w)));
        }

        private int yOf(double distance, int top, int h) {
            double d = Math.min(distance, Simulation.MAX_RANGE);
            return top + h - (int) (d / Simulation.MAX_RANGE * h);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int left = 55, right = 20, top = 40, bottom = 45;
            int w = getWidth() - left - right;
            int h = getHeight() - top - bottom;
            if (w <= 0 || h <= 0) return;

            List<Target> targets = manager.getTargets();

            // Zaman aralığı: en eski kayıttan şu ana kadar
            double minTime = Double.MAX_VALUE;
            for (Target t : targets) {
                minTime = Math.min(minTime, t.getHistory().get(0).time());
            }
            if (targets.isEmpty()) minTime = 0;
            double maxTime = Math.max(simulation.getElapsedSeconds(), minTime + 1.0);
            double span = maxTime - minTime;

            g2.setColor(GREEN);
            g2.drawString("Hedeflerin merkeze uzaklığı (zamana göre)", left, 24);

            for (int i = 0; i <= 5; i++) {
                int y = top + h - h * i / 5;
                g2.setColor(GRID);
                g2.drawLine(left, y, left + w, y);
                g2.setColor(GREEN);
                g2.drawString(String.valueOf((int) (Simulation.MAX_RANGE * i / 5)), 15, y + 5);
            }

            for (int i = 0; i <= 5; i++) {
                int x = left + w * i / 5;
                g2.setColor(GRID);
                g2.drawLine(x, top, x, top + h);
                g2.setColor(GREEN);
                g2.drawString(String.format("%.0f", minTime + span * i / 5), x - 8, top + h + 20);
            }
            g2.drawString("Zaman (sn)", left + w / 2 - 25, top + h + 38);

            // Kritik bölge çizgisi
            int criticalY = yOf(AlertSystem.CRITICAL_RADIUS, top, h);
            g2.setColor(new Color(255, 60, 60, 170));
            g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT,
                    BasicStroke.JOIN_MITER, 10f, new float[] {6f, 6f}, 0f));
            g2.drawLine(left, criticalY, left + w, criticalY);
            g2.setStroke(new BasicStroke(1f));
            g2.drawString("Kritik bölge", left + w - 80, criticalY - 5);

            // Hedef çizgileri
            g2.setStroke(new BasicStroke(2f));
            for (Target t : targets) {
                g2.setColor(colorOf(t));
                int prevX = -1, prevY = -1;
                for (TrackPoint p : t.getHistory()) {
                    int x = xOf(p.time(), minTime, span, left, w);
                    int y = yOf(Math.hypot(p.x(), p.y()), top, h);
                    if (prevX >= 0) {
                        g2.drawLine(prevX, prevY, x, y);
                    }
                    prevX = x;
                    prevY = y;
                }
                // Son kayıttan şu anki konuma kadar uzat
                g2.drawLine(prevX, prevY,
                        xOf(t.getAge(), minTime, span, left, w),
                        yOf(t.getDistance(), top, h));
            }
            g2.setStroke(new BasicStroke(1f));

            // Renk açıklaması
            int ly = top + 15;
            for (Target t : targets) {
                g2.setColor(colorOf(t));
                g2.fillRect(left + 10, ly - 9, 10, 10);
                g2.drawString(t.getLabel(), left + 26, ly);
                ly += 18;
            }
        }
    }

    // ---------- Pencere 3: Uyarı grafiği (sütun) ----------

    private class AlertChart extends LivePanel {
        AlertChart() {
            setBackground(Color.BLACK);
        }

        @Override
        void refresh() {
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int left = 55, right = 20, top = 40, bottom = 45;
            int w = getWidth() - left - right;
            int h = getHeight() - top - bottom;
            if (w <= 0 || h <= 0) return;

            List<Target> targets = manager.getTargets();
            List<Alert> alerts = alertSystem.getHistory();

            g2.setColor(GREEN);
            g2.drawString("Hedef başına uyarı sayısı", left, 24);

            int n = targets.size();
            int[] counts = new int[n];
            int maxCount = 1;
            for (int i = 0; i < n; i++) {
                counts[i] = Report.countForTarget(alerts, targets.get(i).getId());
                maxCount = Math.max(maxCount, counts[i]);
            }
            int step = (int) Math.ceil(maxCount / 5.0);
            int yMax = step * 5;

            for (int i = 0; i <= 5; i++) {
                int y = top + h - h * i / 5;
                g2.setColor(GRID);
                g2.drawLine(left, y, left + w, y);
                g2.setColor(GREEN);
                g2.drawString(String.valueOf(step * i), 25, y + 5);
            }

            if (n == 0) return;

            int slot = w / n;
            int barW = slot / 2;
            for (int i = 0; i < n; i++) {
                int x = left + slot * i + (slot - barW) / 2;
                int barH = counts[i] * h / yMax;
                int y = top + h - barH;

                g2.setColor(colorOf(targets.get(i)));
                g2.fillRect(x, y, barW, barH);

                g2.setColor(GREEN);
                g2.drawString(String.valueOf(counts[i]), x + barW / 2 - 4, y - 6);
                g2.drawString(targets.get(i).getLabel(), x + barW / 2 - 28, top + h + 20);
            }
        }
    }

    // ---------- Pencere 4: Hareket geçmişi (tablo) ----------

    private class HistoryPanel extends LivePanel {
        private final JComboBox<String> combo = new JComboBox<>();
        private final DefaultTableModel model = new DefaultTableModel(
                new String[] {"Zaman (sn)", "X", "Y", "Mesafe", "Yön (°)"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        private String lastKey = "";

        HistoryPanel() {
            setLayout(new BorderLayout());

            for (Target t : manager.getTargets()) {
                combo.addItem(t.getLabel());
            }

            JTable table = new JTable(model);
            table.setBackground(Color.BLACK);
            table.setForeground(GREEN);
            table.setGridColor(GRID);

            combo.addActionListener(e -> refresh());

            add(combo, BorderLayout.NORTH);
            add(new JScrollPane(table), BorderLayout.CENTER);
        }

        @Override
        void refresh() {
            int index = combo.getSelectedIndex();
            if (index < 0) return;

            List<TrackPoint> history = manager.getTargets().get(index).getHistory();
            TrackPoint last = history.get(history.size() - 1);

            // Veri değişmediyse tabloyu yeniden doldurma
            String key = index + ":" + history.size() + ":" + last.time();
            if (key.equals(lastKey)) return;
            lastKey = key;

            model.setRowCount(0);
            for (int i = history.size() - 1; i >= 0; i--) { // En yeni kayıt en üstte
                TrackPoint p = history.get(i);
                double bearing = Math.toDegrees(Math.atan2(p.x(), p.y()));
                if (bearing < 0) bearing += 360;
                model.addRow(new Object[] {
                    String.format("%.1f", p.time()),
                    String.format("%.1f", p.x()),
                    String.format("%.1f", p.y()),
                    String.format("%.1f", Math.hypot(p.x(), p.y())),
                    String.format("%.1f", bearing)
                });
            }
        }
    }

    // Radar ile aynı renk paleti
    private static Color colorOf(Target t) {
        return RadarPanel.TARGET_COLORS[(t.getId() - 1) % RadarPanel.TARGET_COLORS.length];
    }
}