import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Stroke;
import java.awt.geom.Arc2D;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RadarSweep {
    private static final double SWEEP_SPEED_DEG_PER_SEC = 75.0; // Saniyede dönüş açısı
    private static final double FLASH_DURATION_SEC = 0.8;       // Hedef parlama süresi
    private static final int TRAIL_DEGREES = 45;                // Çizginin arkasındaki yeşil iz genişliği

    private double angleDeg = 0.0; // 0 = Kuzey, saat yönünde artar
    private double clock = 0.0;    // Kendi iç saati (saniye)
    private final Map<Integer, Double> flashUntil = new HashMap<>();

    // dt saniye kadar döndürür ve çizginin hedeflerin üstünden geçip geçmediğini kontrol eder
    public void step(double dt, List<Target> targets) {
        if (dt <= 0) return;
        if (dt > 0.2) dt = 0.2; // pencere donarsa sıçrama olmasın

        clock += dt;
        double prevAngle = angleDeg;
        angleDeg = (angleDeg + SWEEP_SPEED_DEG_PER_SEC * dt) % 360.0;

        for (Target t : targets) {
            if (t.getStatus() == TargetStatus.LOST) continue;
            double bearing = bearingOf(t);
            if (crossedAngle(prevAngle, angleDeg, bearing)) {
                flashUntil.put(t.getId(), clock + FLASH_DURATION_SEC);
            }
        }
    }

    public boolean isFlashing(Target t) {
        return clock < flashUntil.getOrDefault(t.getId(), -1.0);
    }

    public double getAngleDeg() {
        return angleDeg;
    }

    public void draw(Graphics2D g2, int cx, int cy, int maxRadius) {
        // Çizginin arkasında sönen yeşil iz
        for (int i = 0; i < TRAIL_DEGREES; i++) {
            int alpha = (int) (90 * (1 - (double) i / TRAIL_DEGREES));
            g2.setColor(new Color(0, 255, 70, alpha));
            // Java açısı: 0 = Doğu, saat yönünün tersi. Pusula açısından dönüştürülür.
            double start = 90.0 - angleDeg + i;
            g2.fill(new Arc2D.Double(cx - maxRadius, cy - maxRadius,
                    2.0 * maxRadius, 2.0 * maxRadius, start, 1.5, Arc2D.PIE));
        }

        // Ana tarama çizgisi
        double rad = Math.toRadians(angleDeg);
        int tipX = cx + (int) Math.round(maxRadius * Math.sin(rad));
        int tipY = cy - (int) Math.round(maxRadius * Math.cos(rad));

        GradientPaint gp = new GradientPaint(
                cx, cy, new Color(0, 255, 70, 255),
                tipX, tipY, new Color(0, 255, 70, 120));
        Paint oldPaint = g2.getPaint();
        Stroke oldStroke = g2.getStroke();

        g2.setPaint(gp);
        g2.setStroke(new BasicStroke(2f));
        g2.drawLine(cx, cy, tipX, tipY);

        g2.setPaint(oldPaint);
        g2.setStroke(oldStroke);
    }

    // Hedefin yönü: 0 = Kuzey, saat yönünde artar (x, y konumundan hesaplanır)
    private double bearingOf(Target t) {
        double deg = Math.toDegrees(Math.atan2(t.getX(), t.getY()));
        return (deg + 360.0) % 360.0;
    }

    // prev -> curr yayı target açısını geçti mi?
    private boolean crossedAngle(double prev, double curr, double target) {
        double span = (curr - prev + 360.0) % 360.0;
        double offset = (target - prev + 360.0) % 360.0;
        return offset <= span;
    }
}