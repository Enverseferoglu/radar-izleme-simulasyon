import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Stroke;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

// Korunan alan: dikdörtgen, kare ya da serbest çizilmiş çokgen (radar koordinatlarında)
public class ProtectedArea {

    public enum State { NORMAL, NEAR, INTRUDED, PREVIEW }

    public static final double WARNING_MARGIN = 40.0; // Alana bu kadar yaklaşan hedef "yaklaşıyor" sayılır

    private final String name;
    private final List<double[]> points; // her nokta {x, y}
    private final Path2D.Double path = new Path2D.Double();
    private final Set<Integer> intruders = ConcurrentHashMap.newKeySet(); // alanın içindeki hedef id'leri

    public ProtectedArea(String name, List<double[]> points) {
        this.name = name;
        this.points = new ArrayList<>(points);
        for (int i = 0; i < this.points.size(); i++) {
            double[] p = this.points.get(i);
            if (i == 0) path.moveTo(p[0], p[1]);
            else path.lineTo(p[0], p[1]);
        }
        path.closePath();
    }

    // ---------- Hazır şekiller ----------

    public static ProtectedArea rectangle(String name, double x1, double y1, double x2, double y2) {
        double minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
        double minY = Math.min(y1, y2), maxY = Math.max(y1, y2);
        List<double[]> pts = new ArrayList<>();
        pts.add(new double[] { minX, minY });
        pts.add(new double[] { maxX, minY });
        pts.add(new double[] { maxX, maxY });
        pts.add(new double[] { minX, maxY });
        return new ProtectedArea(name, pts);
    }

    // Kare: sürüklenen uzun kenar baz alınır, (x1, y1) sabit köşe
    public static ProtectedArea square(String name, double x1, double y1, double x2, double y2) {
        double side = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        double sx = (x2 >= x1) ? x1 + side : x1 - side;
        double sy = (y2 >= y1) ? y1 + side : y1 - side;
        return rectangle(name, x1, y1, sx, sy);
    }

    // ---------- Sorgular ----------

    public String getName() { return name; }

    public boolean contains(double x, double y) {
        return path.contains(x, y);
    }

    // Nokta alanın dışındaysa en yakın kenara uzaklık, içindeyse 0
    public double distanceTo(double x, double y) {
        if (contains(x, y)) return 0;
        double best = Double.MAX_VALUE;
        int n = points.size();
        for (int i = 0; i < n; i++) {
            double[] a = points.get(i);
            double[] b = points.get((i + 1) % n);
            best = Math.min(best, distanceToSegment(x, y, a[0], a[1], b[0], b[1]));
        }
        return best;
    }

    // Tarama çizgisi (0 = Kuzey, saat yönünde) bu alanın üstünden geçiyor mu?
    public boolean intersectsRay(double angleDeg, double maxRange) {
        double rad = Math.toRadians(angleDeg);
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        for (double r = 0; r <= maxRange; r += 4) {
            if (path.contains(r * sin, r * cos)) return true;
        }
        return false;
    }

    // ---------- İhlal takibi ----------

    public boolean isIntruder(int targetId) { return intruders.contains(targetId); }
    public void addIntruder(int targetId) { intruders.add(targetId); }
    public void removeIntruder(int targetId) { intruders.remove(targetId); }
    public boolean hasIntruders() { return !intruders.isEmpty(); }

    public List<double[]> getPoints() {
        return Collections.unmodifiableList(points);
    }

    // ---------- Çizim ----------

    public void draw(Graphics2D g2, int cx, int cy, double scale, State state, boolean sweepOver) {
        int n = points.size();
        int[] xs = new int[n];
        int[] ys = new int[n];
        long sumX = 0;
        long sumY = 0;
        for (int i = 0; i < n; i++) {
            double[] p = points.get(i);
            xs[i] = (int) Math.round(cx + p[0] * scale);
            ys[i] = (int) Math.round(cy - p[1] * scale);
            sumX += xs[i];
            sumY += ys[i];
        }

        Color base;
        switch (state) {
            case INTRUDED: base = new Color(255, 60, 60); break;
            case NEAR:     base = new Color(255, 170, 0); break;
            case PREVIEW:  base = new Color(120, 200, 255); break;
            default:       base = new Color(0, 220, 120); break;
        }

        int fillAlpha = (state == State.PREVIEW) ? 25 : 40;
        if (sweepOver) fillAlpha += 35; // tarama çizgisi üstünden geçerken alan parlar
        if (state == State.INTRUDED) {
            fillAlpha += (int) (25 * (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 150.0)));
        }

        Stroke oldStroke = g2.getStroke();

        g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), fillAlpha));
        g2.fillPolygon(xs, ys, n);

        g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), 220));
        if (state == State.PREVIEW) {
            g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                    10f, new float[] { 6f, 6f }, 0f));
        } else {
            g2.setStroke(new BasicStroke(2f));
        }
        g2.drawPolygon(xs, ys, n);
        g2.setStroke(oldStroke);

        if (!name.isEmpty() && n > 0) {
            String text = name;
            if (state == State.INTRUDED) text += "  İHLAL!";
            else if (state == State.NEAR) text += "  Yaklaşıyor";
            FontMetrics fm = g2.getFontMetrics();
            int mx = (int) (sumX / n) - fm.stringWidth(text) / 2;
            int my = (int) (sumY / n) + fm.getAscent() / 2;
            g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), 255));
            g2.drawString(text, mx, my);
        }
    }

    // ---------- Yardımcı ----------

    private static double distanceToSegment(double px, double py,
                                            double ax, double ay, double bx, double by) {
        double dx = bx - ax;
        double dy = by - ay;
        double lenSq = dx * dx + dy * dy;
        if (lenSq == 0) return Math.hypot(px - ax, py - ay);
        double t = ((px - ax) * dx + (py - ay) * dy) / lenSq;
        t = Math.max(0, Math.min(1, t));
        return Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
    }
}
