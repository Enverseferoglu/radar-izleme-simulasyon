import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

public class Main {

    private static String hintFor(RadarPanel.DrawMode mode) {
        return switch (mode) {
            case RECTANGLE -> "Dikdörtgen: radarda sürükleyip bırak (sağ tık: iptal)";
            case SQUARE -> "Kare: radarda sürükleyip bırak (sağ tık: iptal)";
            case FREE -> "Serbest: köşelere tıkla, sağ tıkla veya ilk noktaya tıklayıp kapat";
            default -> "Korunacak alanı çizmek için bir mod seç";
        };
    }

    public static void main(String[] args) {
        TargetManager manager = new TargetManager();
        manager.createSampleTargets();
        AlertSystem alertSystem = new AlertSystem();

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Radar İzleme ve Simülasyon Sistemi");

            RadarPanel radar = new RadarPanel(manager);
            radar.setAlertSystem(alertSystem);
            InfoPanel infoPanel = new InfoPanel();
            AlertPanel alertPanel = new AlertPanel();

            Runnable refresh = () -> {
                radar.repaint();
                infoPanel.showTarget(radar.getSelectedTarget());
                alertPanel.update(alertSystem.getHistory());
            };

            Simulation simulation = new Simulation(manager, alertSystem, refresh);
            radar.setOnSelectionChanged(infoPanel::showTarget);
            StatsWindows stats = new StatsWindows(frame, manager, alertSystem, simulation);
            AreaLogWindow areaLog = new AreaLogWindow(alertSystem);

            AlertSound alertSound = new AlertSound();
            alertSystem.setOnAlert(alert -> alertSound.play(alert.type()));
            JCheckBox soundCheck = new JCheckBox("Ses", true);
            soundCheck.addActionListener(e -> alertSound.setEnabled(soundCheck.isSelected()));

            // Birinci satır: simülasyon kontrolleri ve canlı durum bilgisi
            JButton startButton = new JButton("Başlat");
            JButton stopButton = new JButton("Durdur");
            JLabel speedLabel = new JLabel("Hız: 1,0x");
            JSlider speedSlider = new JSlider(1, 10, 2);
            JLabel statusLabel = new JLabel("Süre: 00:00  |  Hedef: 3  |  Uyarı: 0");

            startButton.addActionListener(e -> simulation.start());
            stopButton.addActionListener(e -> simulation.stop());
            speedSlider.addChangeListener(e -> {
                double speed = speedSlider.getValue() / 2.0;
                simulation.setSpeed(speed);
                speedLabel.setText(String.format("Hız: %.1fx", speed));
            });

            JPanel controlRow = new JPanel();
            controlRow.add(startButton);
            controlRow.add(stopButton);
            controlRow.add(speedLabel);
            controlRow.add(speedSlider);
            controlRow.add(soundCheck);
            controlRow.add(statusLabel);

            // İkinci satır: korunan alan çizme
            JButton rectButton = new JButton("Dikdörtgen Alan");
            JButton squareButton = new JButton("Kare Alan");
            JButton freeButton = new JButton("Serbest Alan");
            JButton clearAreaButton = new JButton("Alanları Sil");
            JLabel areaHint = new JLabel(hintFor(RadarPanel.DrawMode.NONE));

            rectButton.addActionListener(e -> radar.setDrawMode(RadarPanel.DrawMode.RECTANGLE));
            squareButton.addActionListener(e -> radar.setDrawMode(RadarPanel.DrawMode.SQUARE));
            freeButton.addActionListener(e -> radar.setDrawMode(RadarPanel.DrawMode.FREE));
            clearAreaButton.addActionListener(e -> {
                alertSystem.clearAreas();
                radar.repaint();
            });
            radar.setOnDrawModeChanged(() -> areaHint.setText(hintFor(radar.getDrawMode())));

            JPanel areaRow = new JPanel();
            areaRow.add(rectButton);
            areaRow.add(squareButton);
            areaRow.add(freeButton);
            areaRow.add(clearAreaButton);
            areaRow.add(areaHint);

            // Üçüncü satır: istatistik pencereleri ve rapor
            JButton summaryButton = new JButton("Özet");
            JButton distanceButton = new JButton("Mesafe Grafiği");
            JButton alertChartButton = new JButton("Uyarı Grafiği");
            JButton historyButton = new JButton("Hareket Geçmişi");
            JButton areaLogButton = new JButton("Alan İhlalleri");
            JButton saveButton = new JButton("Raporu Kaydet");

            summaryButton.addActionListener(e -> stats.openSummary());
            distanceButton.addActionListener(e -> stats.openDistanceChart());
            alertChartButton.addActionListener(e -> stats.openAlertChart());
            historyButton.addActionListener(e -> stats.openHistory());
            areaLogButton.addActionListener(e -> areaLog.open());
            saveButton.addActionListener(e -> stats.saveReport());

            JPanel statsRow = new JPanel();
            statsRow.add(summaryButton);
            statsRow.add(distanceButton);
            statsRow.add(alertChartButton);
            statsRow.add(historyButton);
            statsRow.add(areaLogButton);
            statsRow.add(saveButton);

            // Durum satırını 5 kez/sn yeniler (simülasyondan bağımsız)
            Timer statusTimer = new Timer(200, e -> statusLabel.setText(String.format(
                    "Süre: %s  |  Hedef: %d  |  Uyarı: %d",
                    Report.formatTime(simulation.getElapsedSeconds()),
                    manager.getCount(),
                    alertSystem.getHistory().size())));
            statusTimer.start();

            // Radar tarama çizgisini döndürür (simülasyondan bağımsız, ~33 kare/sn)
            final long[] lastTick = { System.nanoTime() };
            Timer sweepTimer = new Timer(30, e -> {
                long now = System.nanoTime();
                double dt = (now - lastTick[0]) / 1e9;
                lastTick[0] = now;
                radar.getSweep().step(dt, manager.getTargets());
                radar.repaint();
            });
            sweepTimer.start();

            JPanel controls = new JPanel(new GridLayout(3, 1));
            controls.add(controlRow);
            controls.add(areaRow);
            controls.add(statsRow);

            // Sağ taraf: üstte hedef bilgisi, altta uyarı geçmişi
            JPanel side = new JPanel(new BorderLayout());
            side.setPreferredSize(new Dimension(300, 0));
            side.add(infoPanel, BorderLayout.CENTER);
            side.add(alertPanel, BorderLayout.SOUTH);

            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.add(radar, BorderLayout.CENTER);
            frame.add(side, BorderLayout.EAST);
            frame.add(controls, BorderLayout.SOUTH);
            frame.setSize(1050, 780);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}