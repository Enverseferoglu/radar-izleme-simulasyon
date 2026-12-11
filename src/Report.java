import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class Report {
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");

    private final TargetManager manager;
    private final AlertSystem alertSystem;

    public Report(TargetManager manager, AlertSystem alertSystem) {
        this.manager = manager;
        this.alertSystem = alertSystem;
    }

    // Saniyeyi "dd:ss" biçimine çevirir (örn. 75 -> 01:15)
    public static String formatTime(double seconds) {
        int total = (int) seconds;
        return String.format("%02d:%02d", total / 60, total % 60);
    }

    public static int countForTarget(List<Alert> alerts, int targetId) {
        int count = 0;
        for (Alert a : alerts) {
            if (a.targetId() == targetId) count++;
        }
        return count;
    }

    public static int countByType(List<Alert> alerts, AlertType type) {
        int count = 0;
        for (Alert a : alerts) {
            if (a.type() == type) count++;
        }
        return count;
    }

    // includeHistory true ise tüm hareket kayıtları da rapora eklenir
    public String generate(double elapsedSeconds, boolean includeHistory) {
        List<Target> targets = manager.getTargets();
        List<Alert> alerts = alertSystem.getHistory();
        StringBuilder sb = new StringBuilder();

        add(sb, "RADAR İZLEME VE SİMÜLASYON RAPORU");
        add(sb, "=================================");
        add(sb, "Oluşturma tarihi : %s", LocalDateTime.now().format(DATE_FORMAT));
        add(sb, "Simülasyon süresi: %s (%.1f sn)", formatTime(elapsedSeconds), elapsedSeconds);
        add(sb, "");

        int active = 0, inAlert = 0, lost = 0;
        for (Target t : targets) {
            switch (t.getStatus()) {
                case ACTIVE -> active++;
                case ALERT -> inAlert++;
                case LOST -> lost++;
            }
        }

        add(sb, "GENEL İSTATİSTİKLER");
        add(sb, "-------------------");
        add(sb, "Toplam hedef : %d", targets.size());
        add(sb, "  Normal     : %d", active);
        add(sb, "  Uyarıda    : %d", inAlert);
        add(sb, "  Kayıp      : %d", lost);
        add(sb, "Toplam uyarı : %d", alerts.size());
        for (AlertType type : AlertType.values()) {
            add(sb, "  %s : %d", type.getDescription(), countByType(alerts, type));
        }
        add(sb, "");

        add(sb, "HEDEF ÖZETİ");
        add(sb, "-----------");
        for (Target t : targets) {
            add(sb, "%s", t.getLabel());
            add(sb, "  Durum         : %s", t.getStatus());
            add(sb, "  Konum         : (%.1f, %.1f)", t.getX(), t.getY());
            add(sb, "  Mesafe / Yön  : %.1f / %.1f°", t.getDistance(), t.getBearing());
            add(sb, "  Hız / Rota    : %.1f / %.1f°", t.getSpeed(), t.getHeading());
            add(sb, "  Kat edilen    : %.1f", t.getDistanceTraveled());
            add(sb, "  Takip süresi  : %.1f sn", t.getAge());
            add(sb, "  Uyarı sayısı  : %d", countForTarget(alerts, t.getId()));
            add(sb, "");
        }

        add(sb, "UYARI GEÇMİŞİ");
        add(sb, "-------------");
        if (alerts.isEmpty()) {
            add(sb, "Uyarı kaydı yok.");
        } else {
            for (Alert a : alerts) {
                add(sb, "%6.1f sn | Hedef %03d | %s (%s)",
                        a.time(), a.targetId(), a.type().getDescription(), a.message());
            }
        }
        add(sb, "");

        if (includeHistory) {
            add(sb, "HAREKET GEÇMİŞİ");
            add(sb, "---------------");
            for (Target t : targets) {
                add(sb, "%s", t.getLabel());
                add(sb, "  %-10s %-9s %-9s %-9s", "Zaman(sn)", "X", "Y", "Mesafe");
                for (TrackPoint p : t.getHistory()) {
                    add(sb, "  %-10.1f %-9.1f %-9.1f %-9.1f",
                            p.time(), p.x(), p.y(), Math.hypot(p.x(), p.y()));
                }
                add(sb, "");
            }
        }

        return sb.toString();
    }

    public void saveToFile(Path path, double elapsedSeconds) throws IOException {
        String text = generate(elapsedSeconds, true)
                .replace("\n", System.lineSeparator());
        Files.writeString(path, text, StandardCharsets.UTF_8);
    }

    private static void add(StringBuilder sb, String format, Object... args) {
        sb.append(String.format(format, args)).append('\n');
    }
}
