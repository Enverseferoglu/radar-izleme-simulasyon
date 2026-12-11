import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public class Target {
    private static final double RECORD_INTERVAL = 0.5; // Konum kaydı aralığı (simülasyon saniyesi)
    private static final int MAX_HISTORY = 120;        // En fazla kaç konum saklanır

    // ---------- Sensör modeli ----------
    private static final Random RNG = new Random();
    private static final double NOISE_AMPLITUDE = 2.5; // Ölçüm hatasının tipik büyüklüğü (radar birimi)
    private static final double NOISE_TIME_CONSTANT = 5.0; // Hatanın değişme hızı (sn): büyük = daha yavaş, titremesiz
    private static final double DROPOUT_RATE = 0.06;   // Saniyede kayıp ölçüm başlama olasılığı
    private static final double DROPOUT_MIN = 0.8;     // Kayıp ölçümün en kısa süresi (sn)
    private static final double DROPOUT_MAX = 2.0;     // Kayıp ölçümün en uzun süresi (sn)
    private static boolean noiseEnabled = true;

    public static void setNoiseEnabled(boolean enabled) {
        noiseEnabled = enabled;
    }

    public static boolean isNoiseEnabled() {
        return noiseEnabled;
    }

    private final int id;

    // Gerçek (fizik) konum: sadece simülasyon içinde kullanılır
    private double trueX;
    private double trueY;

    // Radarın ölçtüğü (gürültülü) konum: ekran, uyarılar ve analizler bunu görür
    private double x;
    private double y;
    private double noiseX = 0; // yavaş değişen ölçüm hatası
    private double noiseY = 0;
    private boolean measurementLost = false;
    private double dropoutRemaining = 0;

    private double vx;
    private double vy;
    private TargetStatus status;

    private final List<TrackPoint> history = new ArrayList<>();
    private double age = 0;              // Takip süresi (saniye)
    private double distanceTraveled = 0; // Toplam kat edilen mesafe
    private double sinceLastRecord = 0;

    public Target(int id, double x, double y) {
        this(id, x, y, 0, 0);
    }

    public Target(int id, double x, double y, double vx, double vy) {
        this.id = id;
        this.trueX = x;
        this.trueY = y;
        this.x = x;
        this.y = y;
        this.vx = vx;
        this.vy = vy;
        this.status = TargetStatus.ACTIVE;
        history.add(new TrackPoint(x, y, 0)); // İlk konum
    }

    public int getId() { return id; }

    // Radarın gördüğü (ölçülen) konum
    public double getX() { return x; }
    public double getY() { return y; }

    // Gerçek konum (gürültüsüz)
    public double getTrueX() { return trueX; }
    public double getTrueY() { return trueY; }

    public double getVx() { return vx; }
    public double getVy() { return vy; }
    public TargetStatus getStatus() { return status; }
    public double getAge() { return age; }
    public double getDistanceTraveled() { return distanceTraveled; }

    // Şu an taze ölçüm alınamıyor mu? (true iken konum izleyicinin tahminidir)
    public boolean isMeasurementLost() { return measurementLost; }

    public List<TrackPoint> getHistory() {
        return Collections.unmodifiableList(history);
    }

    public void setPosition(double x, double y) {
        this.trueX = x;
        this.trueY = y;
        this.x = x;
        this.y = y;
        this.noiseX = 0;
        this.noiseY = 0;
    }

    public void setVelocity(double vx, double vy) {
        this.vx = vx;
        this.vy = vy;
    }

    public void setStatus(TargetStatus status) {
        this.status = status;
    }

    // dt: geçen süre (saniye)
    public void update(double dt, double maxRange) {
        if (status == TargetStatus.LOST) return;

        // Gerçek hareket
        double dx = vx * dt;
        double dy = vy * dt;
        trueX += dx;
        trueY += dy;
        distanceTraveled += Math.hypot(dx, dy);
        age += dt;

        // Radar bu konumu ölçer (gürültü ve kayıp ölçüm burada uygulanır)
        updateSensor(dt);

        // Belirli aralıklarla ölçülen konumu geçmişe kaydet
        sinceLastRecord += dt;
        if (sinceLastRecord >= RECORD_INTERVAL) {
            history.add(new TrackPoint(x, y, age));
            if (history.size() > MAX_HISTORY) {
                history.remove(0); // En eski kaydı at
            }
            sinceLastRecord = 0;
        }

        // Menzilden dışarı çıkıyorsa geri döndür (gerçek konuma göre)
        boolean outside = getTrueDistance() > maxRange;
        boolean movingOut = (trueX * vx + trueY * vy) > 0;
        if (outside && movingOut) {
            vx = -vx;
            vy = -vy;
        }
    }

    private void updateSensor(double dt) {
        if (!noiseEnabled) {
            x = trueX;
            y = trueY;
            noiseX = 0;
            noiseY = 0;
            measurementLost = false;
            dropoutRemaining = 0;
            return;
        }

        // Ölçüm hatası yavaş değişir (Ornstein-Uhlenbeck süreci):
        // hedef titremez, yolu üzerinde hafifçe dalgalanır. dt'den bağımsız çalışır.
        double decay = Math.exp(-dt / NOISE_TIME_CONSTANT);
        double spread = NOISE_AMPLITUDE * Math.sqrt(1 - decay * decay);
        noiseX = noiseX * decay + spread * RNG.nextGaussian();
        noiseY = noiseY * decay + spread * RNG.nextGaussian();

        if (dropoutRemaining > 0) {
            dropoutRemaining -= dt;
            measurementLost = dropoutRemaining > 0;
        } else if (RNG.nextDouble() < DROPOUT_RATE * dt) {
            dropoutRemaining = DROPOUT_MIN + RNG.nextDouble() * (DROPOUT_MAX - DROPOUT_MIN);
            measurementLost = true;
        } else {
            measurementLost = false;
        }

        // Ölçüm kayıpken izleyici hedefi tahmini konumda ilerletir (hedef donmaz, zıplamaz);
        // sadece "taze ölçüm yok" bilgisi measurementLost ile işaretlenir
        x = trueX + noiseX;
        y = trueY + noiseY;
    }

    public double getSpeed() {
        return Math.hypot(vx, vy);
    }

    // Ölçülen konuma göre radar merkezine uzaklık
    public double getDistance() {
        return Math.hypot(x, y);
    }

    // Gerçek konuma göre uzaklık (menzil sınırı kontrolü için)
    public double getTrueDistance() {
        return Math.hypot(trueX, trueY);
    }

    // Hedefin radar merkezine göre yönü: 0° = kuzey, saat yönünde artar
    public double getBearing() {
        return normalizeAngle(Math.toDegrees(Math.atan2(x, y)));
    }

    // Hedefin gittiği yön (rota)
    public double getHeading() {
        return normalizeAngle(Math.toDegrees(Math.atan2(vx, vy)));
    }

    private double normalizeAngle(double deg) {
        return deg < 0 ? deg + 360 : deg;
    }

    public String getLabel() {
        return String.format("Hedef %03d", id);
    }

    @Override
    public String toString() {
        return String.format("%s | X: %.1f | Y: %.1f | Mesafe: %.1f | Yön: %.1f° | Hız: %.1f | Durum: %s",
                getLabel(), x, y, getDistance(), getBearing(), getSpeed(), status);
    }
}