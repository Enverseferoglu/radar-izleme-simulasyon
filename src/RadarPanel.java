import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

public class RadarPanel extends JPanel {

    public enum DrawMode { NONE, RECTANGLE, SQUARE, FREE }

    private static final int RING_COUNT = 5;
    private static final double MAX_RANGE = Simulation.MAX_RANGE;
    private static final Color RADAR_GREEN = new Color(0, 255, 70);
    private static final Color GRID_GREEN = new Color(0, 120, 40);

    public static final Color[] TARGET_COLORS = {
        new Color(255, 80, 80),
        new Color(255, 220, 60),
        new Color(80, 200, 255),
        new Color(255, 120, 255),
        new Color(255, 160, 50)
    };

    private final TargetManager manager;
    private final RadarSweep sweep = new RadarSweep();
    private AlertSystem alertSystem;
    private Target selectedTarget;
    private Consumer<Target> onSelectionChanged;

    // Alan çizme durumu
    private DrawMode drawMode = DrawMode.NONE;
    private double[] dragStart;
    private double[] dragCurrent;
    private double[] hoverPoint;
    private final List<double[]> freePoints = new ArrayList<>();
    private int areaCounter = 1;
    private Runnable onDrawModeChanged;

    public RadarPanel(TargetManager manager) {
        this.manager = manager;
        setBackground(Color.BLACK);

        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                handlePress(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                handleRelease(e);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                handleMove(e);
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                handleMove(e);
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    public Target getSelectedTarget() {
        return selectedTarget;
    }

    public RadarSweep getSweep() {
        return sweep;
    }

    public void setAlertSystem(AlertSystem alertSystem) {
        this.alertSystem = alertSystem;
    }

    public void setOnSelectionChanged(Consumer<Target> listener) {
        this.onSelectionChanged = listener;
    }

    public void setOnDrawModeChanged(Runnable listener) {
        this.onDrawModeChanged = listener;
    }

    public DrawMode getDrawMode() {
        return drawMode;
    }

    // Alan çizme modunu değiştirir (NONE = normal hedef seçme)
    public void setDrawMode(DrawMode mode) {
        this.drawMode = mode;
        dragStart = null;
        dragCurrent = null;
        hoverPoint = null;
        freePoints.clear();
        setCursor(mode == DrawMode.NONE
                ? Cursor.getDefaultCursor()
                : Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
        if (onDrawModeChanged != null) {
            onDrawModeChanged.run();
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);

        int cx = getWidth() / 2;
        int cy = getHeight() / 2;
        int maxRadius = getMaxRadius();

        sweep.draw(g2, cx, cy, maxRadius);   // en altta: yeşil tarama alanı
        drawAngleLines(g2, cx, cy, maxRadius);
        drawRings(g2, cx, cy, maxRadius);
        drawDirectionLabels(g2, cx, cy, maxRadius);
        drawCriticalZone(g2, cx, cy);
        drawAreas(g2, cx, cy);
        drawPreview(g2, cx, cy);
        drawTrails(g2);
        drawTargets(g2);

        g2.setColor(RADAR_GREEN);
        g2.fillOval(cx - 3, cy - 3, 6, 6);
    }

    // ---------- Koordinat dönüşümleri ----------

    private int getMaxRadius() {
        return Math.min(getWidth(), getHeight()) / 2 - 40;
    }

    private double scale() {
        return getMaxRadius() / MAX_RANGE;
    }

    private int toScreenX(double x) {
        return (int) Math.round(getWidth() / 2.0 + x * scale());
    }

    private int toScreenY(double y) {
        return (int) Math.round(getHeight() / 2.0 - y * scale());
    }

    // Ekran pikselini radar koordinatına çevirir
    private double[] toRadar(int sx, int sy) {
        return new double[] {
            (sx - getWidth() / 2.0) / scale(),
            (getHeight() / 2.0 - sy) / scale()
        };
    }

    // ---------- Radar zemini ----------

    private void drawRings(Graphics2D g2, int cx, int cy, int maxRadius) {
        for (int i = 1; i <= RING_COUNT; i++) {
            int r = maxRadius * i / RING_COUNT;
            g2.setColor(i == RING_COUNT ? RADAR_GREEN : GRID_GREEN);
            g2.drawOval(cx - r, cy - r, 2 * r, 2 * r);

            g2.setColor(GRID_GREEN);
            int rangeValue = (int) (MAX_RANGE * i / RING_COUNT);
            g2.drawString(String.valueOf(rangeValue), cx + 4, cy - r + 14);
        }
    }

    private void drawAngleLines(Graphics2D g2, int cx, int cy, int maxRadius) {
        g2.setColor(GRID_GREEN);
        for (int deg = 0; deg < 360; deg += 30) {
            double rad = Math.toRadians(deg);
            int x2 = cx + (int) (maxRadius * Math.sin(rad));
            int y2 = cy - (int) (maxRadius * Math.cos(rad));
            g2.drawLine(cx, cy, x2, y2);
        }
    }

    private void drawDirectionLabels(Graphics2D g2, int cx, int cy, int maxRadius) {
        g2.setColor(RADAR_GREEN);
        g2.drawString("N", cx - 4, cy - maxRadius - 10);
        g2.drawString("S", cx - 4, cy + maxRadius + 22);
        g2.drawString("E", cx + maxRadius + 10, cy + 5);
        g2.drawString("W", cx - maxRadius - 20, cy + 5);
    }

    // ---------- Kritik bölge (7. aşama) ----------

    private void drawCriticalZone(Graphics2D g2, int cx, int cy) {
        int r = (int) Math.round(AlertSystem.CRITICAL_RADIUS * scale());
        float[] dash = {6f, 6f};

        g2.setColor(new Color(255, 60, 60, 140));
        g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT,
                BasicStroke.JOIN_MITER, 10f, dash, 0f));
        g2.drawOval(cx - r, cy - r, 2 * r, 2 * r);
        g2.setStroke(new BasicStroke(1f));

        g2.drawString("KRİTİK BÖLGE", cx - 38, cy + r + 14);
    }

    // ---------- Korunan alanlar ----------

    private void drawAreas(Graphics2D g2, int cx, int cy) {
        if (alertSystem == null) return;
        double s = scale();
        for (ProtectedArea area : alertSystem.getAreas()) {
            ProtectedArea.State state = ProtectedArea.State.NORMAL;
            if (area.hasIntruders()) {
                state = ProtectedArea.State.INTRUDED;
            } else if (isAnyTargetNear(area)) {
                state = ProtectedArea.State.NEAR;
            }
            boolean sweepOver = area.intersectsRay(sweep.getAngleDeg(), MAX_RANGE);
            area.draw(g2, cx, cy, s, state, sweepOver);
        }
    }

    // Alana yaklaşan (henüz girmemiş) hedef var mı?
    private boolean isAnyTargetNear(ProtectedArea area) {
        for (Target t : manager.getTargets()) {
            if (t.getStatus() == TargetStatus.LOST) continue;
            if (area.contains(t.getX(), t.getY())) continue;
            if (area.distanceTo(t.getX(), t.getY()) <= ProtectedArea.WARNING_MARGIN) {
                return true;
            }
        }
        return false;
    }

    // Çizilmekte olan alanın önizlemesi
    private void drawPreview(Graphics2D g2, int cx, int cy) {
        if ((drawMode == DrawMode.RECTANGLE || drawMode == DrawMode.SQUARE)
                && dragStart != null && dragCurrent != null) {
            ProtectedArea preview = (drawMode == DrawMode.SQUARE)
                    ? ProtectedArea.square("", dragStart[0], dragStart[1], dragCurrent[0], dragCurrent[1])
                    : ProtectedArea.rectangle("", dragStart[0], dragStart[1], dragCurrent[0], dragCurrent[1]);
            preview.draw(g2, cx, cy, scale(), ProtectedArea.State.PREVIEW, false);
        } else if (drawMode == DrawMode.FREE && !freePoints.isEmpty()) {
            Color c = new Color(120, 200, 255);
            g2.setColor(c);
            g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                    10f, new float[] { 6f, 6f }, 0f));

            for (int i = 1; i < freePoints.size(); i++) {
                double[] a = freePoints.get(i - 1);
                double[] b = freePoints.get(i);
                g2.drawLine(toScreenX(a[0]), toScreenY(a[1]), toScreenX(b[0]), toScreenY(b[1]));
            }
            double[] last = freePoints.get(freePoints.size() - 1);
            if (hoverPoint != null) {
                g2.drawLine(toScreenX(last[0]), toScreenY(last[1]),
                            toScreenX(hoverPoint[0]), toScreenY(hoverPoint[1]));
            }
            g2.setStroke(new BasicStroke(1f));

            for (double[] p : freePoints) {
                g2.fillOval(toScreenX(p[0]) - 3, toScreenY(p[1]) - 3, 6, 6);
            }
        }
    }

    // ---------- İz çizgileri ----------

    private void drawTrails(Graphics2D g2) {
        for (Target t : manager.getTargets()) {
            List<TrackPoint> h = t.getHistory();
            int n = h.size();
            if (n == 0) continue;
            Color base = colorOf(t);
            boolean selected = (t == selectedTarget);
            int maxAlpha = selected ? 255 : 170;

            g2.setStroke(new BasicStroke(selected ? 2f : 1f));

            for (int i = 1; i < n; i++) {
                int alpha = 30 + (int) ((maxAlpha - 30) * (double) i / n);
                g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), alpha));
                g2.drawLine(toScreenX(h.get(i - 1).x()), toScreenY(h.get(i - 1).y()),
                            toScreenX(h.get(i).x()), toScreenY(h.get(i).y()));
            }

            TrackPoint last = h.get(n - 1);
            g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), maxAlpha));
            g2.drawLine(toScreenX(last.x()), toScreenY(last.y()),
                        toScreenX(t.getX()), toScreenY(t.getY()));
        }
        g2.setStroke(new BasicStroke(1f));
    }

    // ---------- Hedefler ----------

    private Color colorOf(Target t) {
        if (t.getStatus() == TargetStatus.LOST) {
            return Color.GRAY;
        }
        return TARGET_COLORS[(t.getId() - 1) % TARGET_COLORS.length];
    }

    private boolean isAnomalous(Target t) {
        return alertSystem != null && alertSystem.getAnomalyDetector().isFlagged(t.getId());
    }

    private void drawTargets(Graphics2D g2) {
        float[] dash = {4f, 4f};
        for (Target t : manager.getTargets()) {
            int sx = toScreenX(t.getX());
            int sy = toScreenY(t.getY());
            int infoY = sy + 22; // hedefin altına yazılan durum satırlarının konumu

            // Tarama çizgisi geçince hedefin etrafında kısa süre parlayan halka
            if (sweep.isFlashing(t)) {
                g2.setColor(new Color(0, 255, 70, 160));
                g2.fillOval(sx - 12, sy - 12, 24, 24);
            }

            g2.setColor(colorOf(t));
            if (t.isMeasurementLost()) {
                // Taze ölçüm yok: içi boş, kesikli daire (konum izleyicinin tahmini)
                g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT,
                        BasicStroke.JOIN_MITER, 10f, dash, 0f));
                g2.drawOval(sx - 6, sy - 6, 12, 12);
                g2.setStroke(new BasicStroke(1f));
                g2.drawString(t.getLabel(), sx + 10, sy - 8);
                g2.setColor(Color.LIGHT_GRAY);
                g2.drawString("ÖLÇÜM YOK (TAHMİN)", sx + 10, infoY);
                infoY += 14;
            } else {
                g2.fillOval(sx - 6, sy - 6, 12, 12);
                g2.drawString(t.getLabel(), sx + 10, sy - 8);
            }

            // Anomali tespiti: normal hareketinden belirgin sapan hedef
            if (isAnomalous(t)) {
                Color magenta = new Color(255, 100, 255);
                g2.setColor(magenta);
                g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT,
                        BasicStroke.JOIN_MITER, 10f, dash, 0f));
                g2.drawOval(sx - 20, sy - 20, 40, 40);
                g2.setStroke(new BasicStroke(1f));
                g2.drawString("ANOMALİ", sx + 10, infoY);
                infoY += 14;
            }

            // Uyarıdaki hedefin etrafında nabız atan kırmızı halka
            if (t.getStatus() == TargetStatus.ALERT) {
                int pulse = (int) (3 * Math.sin(System.currentTimeMillis() / 120.0));
                int rr = 15 + pulse;
                g2.setColor(Color.RED);
                g2.setStroke(new BasicStroke(2f));
                g2.drawOval(sx - rr, sy - rr, 2 * rr, 2 * rr);
                g2.setStroke(new BasicStroke(1f));
                g2.drawString("UYARI", sx + 10, infoY);
                infoY += 14;
            }

            if (t == selectedTarget) {
                g2.setColor(Color.WHITE);
                g2.drawOval(sx - 11, sy - 11, 22, 22);
            }
        }
    }

    // ---------- Fare olayları ----------

    private void handlePress(MouseEvent e) {
        if (drawMode == DrawMode.NONE) {
            selectTargetAt(e.getX(), e.getY());
            return;
        }

        // Sağ tık: serbest alanı kapatır, diğer modlarda çizimi iptal eder
        if (SwingUtilities.isRightMouseButton(e)) {
            if (drawMode == DrawMode.FREE) {
                finishFreeArea();
            } else {
                setDrawMode(DrawMode.NONE);
            }
            return;
        }

        double[] p = toRadar(e.getX(), e.getY());

        if (drawMode == DrawMode.RECTANGLE || drawMode == DrawMode.SQUARE) {
            dragStart = p;
            dragCurrent = p;
        } else if (drawMode == DrawMode.FREE) {
            // 3+ nokta varken ilk noktaya tıklamak alanı kapatır
            if (freePoints.size() >= 3) {
                double[] first = freePoints.get(0);
                double distPx = Math.hypot((first[0] - p[0]) * scale(), (first[1] - p[1]) * scale());
                if (distPx < 12) {
                    finishFreeArea();
                    return;
                }
            }
            freePoints.add(p);
            hoverPoint = p;
        }
        repaint();
    }

    private void handleRelease(MouseEvent e) {
        if ((drawMode == DrawMode.RECTANGLE || drawMode == DrawMode.SQUARE)
                && dragStart != null && SwingUtilities.isLeftMouseButton(e)) {
            finishDragArea();
        }
    }

    private void handleMove(MouseEvent e) {
        if (drawMode == DrawMode.NONE) return;
        double[] p = toRadar(e.getX(), e.getY());
        if (dragStart != null) dragCurrent = p;
        if (drawMode == DrawMode.FREE) hoverPoint = p;
        repaint();
    }

    private void finishDragArea() {
        double[] a = dragStart;
        double[] b = dragCurrent;
        dragStart = null;
        dragCurrent = null;

        if (a == null || b == null || alertSystem == null) {
            repaint();
            return;
        }

        // Çok küçük sürüklemeyi (yanlışlıkla tık) yok say, mod açık kalsın
        double wPx = Math.abs(b[0] - a[0]) * scale();
        double hPx = Math.abs(b[1] - a[1]) * scale();
        if (wPx < 8 && hPx < 8) {
            repaint();
            return;
        }

        String name = "Korunan Alan " + areaCounter++;
        ProtectedArea area = (drawMode == DrawMode.SQUARE)
                ? ProtectedArea.square(name, a[0], a[1], b[0], b[1])
                : ProtectedArea.rectangle(name, a[0], a[1], b[0], b[1]);
        alertSystem.addArea(area);
        setDrawMode(DrawMode.NONE);
    }

    private void finishFreeArea() {
        if (freePoints.size() >= 3 && alertSystem != null) {
            String name = "Korunan Alan " + areaCounter++;
            alertSystem.addArea(new ProtectedArea(name, new ArrayList<>(freePoints)));
        }
        setDrawMode(DrawMode.NONE);
    }

    // ---------- Hedef seçme ----------

    private void selectTargetAt(int mouseX, int mouseY) {
        Target closest = null;
        double closestDist = 15;

        for (Target t : manager.getTargets()) {
            double d = Math.hypot(toScreenX(t.getX()) - mouseX,
                                  toScreenY(t.getY()) - mouseY);
            if (d < closestDist) {
                closestDist = d;
                closest = t;
            }
        }

        selectedTarget = closest;
        if (onSelectionChanged != null) {
            onSelectionChanged.accept(selectedTarget);
        }
        repaint();
    }
}