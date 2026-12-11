import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public class AlertSystem {
    public static final double CRITICAL_RADIUS = 80.0;         // Kritik bölge yarıçapı
    private static final double ZONE_EXIT_RADIUS = 90.0;       // Bölgeden çıkış eşiği
    private static final double SPEED_CHANGE_RATIO = 0.30;     // %30'dan fazla hız değişimi
    private static final double COURSE_CHANGE_DEG = 30.0;      // 30°'den fazla rota değişimi
    private static final double HIGHLIGHT_SECONDS = 5.0;       // Uyarı vurgusu süresi
    private static final double AREA_EXIT_MARGIN = 6.0;        // Alandan çıkış sayılması için kenardan uzaklık (gürültü payı)

    private final List<Alert> history = new ArrayList<>();
    private final Map<Integer, Double> lastSpeed = new HashMap<>();
    private final Map<Integer, Double> lastHeading = new HashMap<>();
    private final Set<Integer> inCriticalZone = new HashSet<>();
    private final Map<Integer, Double> highlightUntil = new HashMap<>();
    private final List<ProtectedArea> areas = new CopyOnWriteArrayList<>();
    private final List<AreaEvent> areaEvents = new CopyOnWriteArrayList<>();
    private final Map<String, Double> areaEntryTime = new HashMap<>();
    private final AnomalyDetector anomalyDetector = new AnomalyDetector();
    private Consumer<Alert> onAlert;

    // Her yeni uyarıda çağrılacak fonksiyonu belirler (ses, log vb. için)
    public void setOnAlert(Consumer<Alert> listener) {
        this.onAlert = listener;
    }

    // ---------- Korunan alanlar ----------

    public void addArea(ProtectedArea area) {
        areas.add(area);
    }

    public void clearAreas() {
        areas.clear();
        areaEntryTime.clear();
    }

    public List<ProtectedArea> getAreas() {
        return Collections.unmodifiableList(areas);
    }

    public AnomalyDetector getAnomalyDetector() {
        return anomalyDetector;
    }

    // Alan giriş/çıkış kayıtları (eskiden yeniye)
    public List<AreaEvent> getAreaEvents() {
        return Collections.unmodifiableList(areaEvents);
    }

    // Her simülasyon güncellemesinde çağrılır
    public void analyze(List<Target> targets, double time) {
        for (Target t : targets) {
            if (t.getStatus() == TargetStatus.LOST) continue;
            checkMotion(t, time);
            checkZone(t, time);
            checkAreas(t, time);
            anomalyDetector.analyze(t, time);
            updateStatus(t, time);
        }
    }

    public List<Alert> getHistory() {
        return Collections.unmodifiableList(history);
    }

    // ---------- Kurallar ----------

    private void checkMotion(Target t, double time) {
        double speed = t.getSpeed();
        double heading = t.getHeading();
        Double prevSpeed = lastSpeed.get(t.getId());
        Double prevHeading = lastHeading.get(t.getId());

        if (prevSpeed != null && prevSpeed > 0) {
            double ratio = Math.abs(speed - prevSpeed) / prevSpeed;
            if (ratio > SPEED_CHANGE_RATIO) {
                raise(t, time, AlertType.SPEED_CHANGE,
                        String.format("Hız %.1f -> %.1f", prevSpeed, speed));
            }
        }

        // Menzil sınırında geri dönüş normal sayılır, uyarı üretmez
        if (prevHeading != null && t.getTrueDistance() <= Simulation.MAX_RANGE) {
            double diff = angleDifference(prevHeading, heading);
            if (diff > COURSE_CHANGE_DEG) {
                raise(t, time, AlertType.COURSE_CHANGE,
                        String.format("Rota %.0f° -> %.0f°", prevHeading, heading));
            }
        }

        lastSpeed.put(t.getId(), speed);
        lastHeading.put(t.getId(), heading);
    }

    private void checkZone(Target t, double time) {
        double d = t.getDistance();
        boolean inside = inCriticalZone.contains(t.getId());

        if (!inside && d < CRITICAL_RADIUS) {
            inCriticalZone.add(t.getId());
            raise(t, time, AlertType.CRITICAL_ZONE,
                    String.format("Mesafe %.1f", d));
        } else if (inside && d > ZONE_EXIT_RADIUS) {
            inCriticalZone.remove(t.getId());
        }
    }

    // Hedef korunan bir alana girerse uyarı üretir, çıkınca ihlali kaldırır
    private void checkAreas(Target t, double time) {
        for (ProtectedArea area : areas) {
            boolean inside = area.contains(t.getX(), t.getY());
            boolean wasInside = area.isIntruder(t.getId());

            String key = area.getName() + "|" + t.getId();

            if (inside && !wasInside) {
                area.addIntruder(t.getId());
                areaEntryTime.put(key, time);
                areaEvents.add(new AreaEvent(time, area.getName(), t.getId(), true, 0));
                raise(t, time, AlertType.CRITICAL_ZONE,
                        area.getName() + " alanına girdi");
            } else if (!inside && wasInside
                    && area.distanceTo(t.getX(), t.getY()) > AREA_EXIT_MARGIN) {
                // Ölçüm gürültüsü kenarda giriş-çıkış titremesi yapmasın diye çıkış payı var
                area.removeIntruder(t.getId());
                Double enteredAt = areaEntryTime.remove(key);
                double stayed = (enteredAt == null) ? 0 : time - enteredAt;
                areaEvents.add(new AreaEvent(time, area.getName(), t.getId(), false, stayed));
            }
        }
    }

    private boolean inAnyArea(Target t) {
        for (ProtectedArea area : areas) {
            if (area.isIntruder(t.getId())) return true;
        }
        return false;
    }

    private void updateStatus(Target t, double time) {
        boolean alerting = inCriticalZone.contains(t.getId())
                || inAnyArea(t)
                || time < highlightUntil.getOrDefault(t.getId(), -1.0);
        t.setStatus(alerting ? TargetStatus.ALERT : TargetStatus.ACTIVE);
    }

    // ---------- Yardımcılar ----------

    private void raise(Target t, double time, AlertType type, String message) {
        Alert alert = new Alert(time, t.getId(), type, message);
        history.add(alert);
        highlightUntil.put(t.getId(), time + HIGHLIGHT_SECONDS);

        if (onAlert != null) {
            onAlert.accept(alert);
        }
    }

    // İki açı arasındaki en küçük fark (0-180)
    private double angleDifference(double a, double b) {
        double d = Math.abs(a - b) % 360;
        return d > 180 ? 360 - d : d;
    }
}