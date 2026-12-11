import java.awt.Color;
import java.util.List;

public class TargetAnalytics {

    // En yakın güvenli/korunan bölgeye tahmini varış süresi (saniye), yaklaşmıyorsa -1
    public static double estimateEtaSeconds(Target t, List<RadarZone> zones) {
        if (t == null || t.getStatus() == TargetStatus.LOST) return -1.0;

        double speed = t.getSpeed();
        if (speed <= 0.05) return -1.0;

        double bestEta = Double.POSITIVE_INFINITY;

        for (RadarZone z : zones) {
            if (z.getKind() != RadarZone.Kind.SAFE) continue;

            double dx = z.getCenterX() - t.getX();
            double dy = z.getCenterY() - t.getY();
            double dist = Math.hypot(dx, dy);
            double edgeDist = Math.max(0.0, dist - z.getRadius());

            // Hız vektörünün bölge merkezine doğru bileşeni
            double closingSpeed = (t.getVx() * dx + t.getVy() * dy) / Math.max(dist, 1e-6);
            if (closingSpeed > 0.1) {
                double eta = edgeDist / closingSpeed;
                if (eta < bestEta) {
                    bestEta = eta;
                }
            }
        }

        return Double.isFinite(bestEta) ? bestEta : -1.0;
    }

    public static String formatEtaText(Target t, List<RadarZone> zones) {
        double eta = estimateEtaSeconds(t, zones);
        if (eta < 0) return "Güvenli bölgeye yaklaşmıyor";
        if (eta < 0.5) return "Güvenli bölgede / ulaştı";
        return String.format("Güvenli bölgeye %.1f sn kaldı", eta);
    }

    // 0..100 arası risk skoru: uzaklık, hız, ihlal/uyarı sayısı ve ani yön değişimi
    public static int computeRiskScore(Target t, List<Alert> allAlerts, List<RadarZone> zones) {
        if (t == null || t.getStatus() == TargetStatus.LOST) return 0;

        // 1. Uzaklık puanı (0..35): merkeze veya bölgeye yaklaştıkça artar
        double minDist = t.getDistance();
        for (RadarZone z : zones) {
            double d = Math.max(0.0, z.distanceToCenter(t.getX(), t.getY()) - z.getRadius());
            minDist = Math.min(minDist, d);
        }
        double proximityRatio = 1.0 - Math.min(1.0, minDist / Simulation.MAX_RANGE);
        double distanceScore = proximityRatio * 35.0;

        // 2. Hız puanı (0..25): hız arttıkça puan artar
        double speedRatio = Math.min(1.0, t.getSpeed() / 50.0);
        double speedScore = speedRatio * 25.0;

        // 3. İhlal / uyarı sayısı puanı (0..25)
        int alertCount = Report.countForTarget(allAlerts, t.getId());
        double violationScore = Math.min(25.0, alertCount * 6.0);

        // 4. Ani yön / rota değişimi puanı (0..15)
        int courseChanges = 0;
        for (Alert a : allAlerts) {
            if (a.targetId() == t.getId() && a.type() == AlertType.COURSE_CHANGE) {
                courseChanges++;
            }
        }
        double maneuverScore = Math.min(15.0, courseChanges * 5.0);

        int total = (int) Math.round(distanceScore + speedScore + violationScore + maneuverScore);
        return Math.max(0, Math.min(100, total));
    }

    // 0 -> Yeşil, 50 -> Sarı, 100 -> Kırmızı
    public static Color riskColor(int score) {
        int clamped = Math.max(0, Math.min(100, score));
        double ratio = clamped / 100.0;

        int r, g, b = 30;
        if (ratio < 0.5) {
            double t = ratio / 0.5;
            r = (int) Math.round(255 * t);
            g = 220;
        } else {
            double t = (ratio - 0.5) / 0.5;
            r = 255;
            g = (int) Math.round(220 * (1.0 - t));
        }
        return new Color(r, g, b);
    }
}
