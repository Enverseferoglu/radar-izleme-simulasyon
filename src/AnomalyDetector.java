import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

// Her hedefin kendi "normal" hareketini radar ölçümlerinden öğrenir,
// bu normalden istatistiksel olarak çok sapınca anomali işaretler (z-skoru yöntemi).
//
// Çalışma mantığı:
//  1. Ölçülen konumlardan (gürültülü) en küçük kareler yöntemiyle hız vektörü tahmin edilir.
//  2. Tahmin edilen hızdan iki özellik çıkarılır: ivme (hız değişimi) ve dönüş hızı (rota değişimi).
//  3. Her özellik için hedefin kendi ortalaması ve standart sapması öğrenilir (üstel ağırlıklı).
//  4. Normalden sapmalar CUSUM yöntemiyle biriktirilir; birikmiş sapma eşiği aşınca anomali sayılır.
//     (Tek bir gürültülü ölçüm alarm vermez, art arda gelen anlamlı sapma verir.)
public class AnomalyDetector {
    private static final double SAMPLE_INTERVAL = 1.0;  // Örnekleme aralığı (simülasyon saniyesi)
    private static final double WINDOW_SECONDS = 3.0;   // Hız tahmini için bakılan geçmiş
    private static final int MIN_SAMPLES = 3;           // Hız tahmini için en az örnek
    private static final int WARMUP = 10;               // Öğrenme tamamlanmadan alarm verme
    private static final double CUSUM_K = 1.0;          // Her örnekte "normal sayılan" pay (standart sapma cinsinden)
    private static final double CUSUM_H = 5.0;          // Birikmiş sapma bu değeri aşarsa anomali
    private static final double LEARN_Z = 3.0;          // Bundan büyük sapmalar normali öğrenmeye katılmaz
    private static final double COOLDOWN = 6.0;         // Aynı hedefte iki anomali arası en az süre
    private static final double FLAG_SECONDS = 5.0;     // Radarda işaretin kalma süresi
    private static final double MAX_GAP = 5.0;          // Bu süreden uzun ölçüm boşluğunda karşılaştırma yapılmaz
    private static final double MIN_STD_ACCEL = 1.0;    // Ivme için en küçük standart sapma
    private static final double MIN_STD_TURN = 3.0;     // Dönüş hızı için en küçük standart sapma
    private static final double MIN_ALPHA = 0.05;       // Unutma hızı (küçük = yavaş unutur)
    private static final double EDGE_MARGIN = 30.0;     // Menzil kenarına bu kadar yakınken analiz yapılmaz

    private final Map<Integer, Model> models = new HashMap<>();
    private final List<AnomalyEvent> events = new CopyOnWriteArrayList<>();
    private double latestTime = 0;

    public List<AnomalyEvent> getEvents() {
        return Collections.unmodifiableList(events);
    }

    // Hedef şu an anomalili olarak işaretli mi? (radarda göstermek için)
    public boolean isFlagged(int targetId) {
        Model m = models.get(targetId);
        return m != null && m.flagUntil > latestTime;
    }

    // Her simülasyon güncellemesinde, hedef başına bir kez çağrılır
    public void analyze(Target t, double time) {
        latestTime = time;
        Model m = models.computeIfAbsent(t.getId(), k -> new Model());

        // Ölçüm kaybında tahmini konum öğrenmeye karışmasın: geçmişi sıfırla
        if (t.isMeasurementLost()) {
            m.samples.clear();
            m.hasPrev = false;
            return;
        }
        if (time - m.lastSampleTime < SAMPLE_INTERVAL) return;

        // Menzil kenarında hedef geri döner (normal davranış), bu dönüş anomali sayılmasın
        if (t.getDistance() >= Simulation.MAX_RANGE - EDGE_MARGIN) {
            m.samples.clear();
            m.hasPrev = false;
            m.lastSampleTime = time;
            return;
        }
        m.lastSampleTime = time;

        m.samples.addLast(new double[] { time, t.getX(), t.getY() });
        while (!m.samples.isEmpty() && time - m.samples.peekFirst()[0] > WINDOW_SECONDS) {
            m.samples.removeFirst();
        }
        if (m.samples.size() < MIN_SAMPLES) return;

        double[] v = estimateVelocity(m.samples);
        if (v == null) return;

        double speed = Math.hypot(v[0], v[1]);
        double heading = Math.toDegrees(Math.atan2(v[0], v[1]));
        if (heading < 0) heading += 360;

        if (m.hasPrev) {
            double dt = time - m.prevTime;
            if (dt > 0.1 && dt <= MAX_GAP) {
                double accel = (speed - m.prevSpeed) / dt;
                double turn = signedAngleDiff(m.prevHeading, heading) / dt;
                evaluate(t, m, time, accel, turn);
            }
        }

        m.prevSpeed = speed;
        m.prevHeading = heading;
        m.prevTime = time;
        m.hasPrev = true;
    }

    private void evaluate(Target t, Model m, double time, double accel, double turn) {
        boolean ready = m.accel.count >= WARMUP && m.turn.count >= WARMUP;

        double zAccel = m.accel.observe(accel);
        double zTurn = m.turn.observe(turn);

        double sAccel = m.accel.cusum();
        double sTurn = m.turn.cusum();
        boolean accelOut = sAccel > CUSUM_H;
        boolean turnOut = sTurn > CUSUM_H;

        if (ready && (accelOut || turnOut) && time - m.lastEvent >= COOLDOWN) {
            boolean useTurn = turnOut && (!accelOut || sTurn >= sAccel);
            AnomalyEvent e;
            if (useTurn) {
                e = new AnomalyEvent(time, t.getId(), "Dönüş hızı", sTurn,
                        String.format("%.1f °/sn (normal %.1f ± %.1f)",
                                turn, m.turn.mean, m.turn.std()));
            } else {
                e = new AnomalyEvent(time, t.getId(), "Hız değişimi", sAccel,
                        String.format("%.1f /sn² (normal %.1f ± %.1f)",
                                accel, m.accel.mean, m.accel.std()));
            }
            events.add(e);
            m.lastEvent = time;
            m.flagUntil = time + FLAG_SECONDS;
            m.accel.resetCusum();
            m.turn.resetCusum();
        } else if (ready && (accelOut || turnOut)) {
            // Bekleme süresindeyken birikimi sıfırla ki alarm art arda tekrarlanmasın
            m.accel.resetCusum();
            m.turn.resetCusum();
        }

        // Aykırı değerler öğrenilen normali bozmasın diye modele katılmaz
        // (öğrenme döneminde her şey katılır)
        if (!ready || Math.abs(zAccel) <= LEARN_Z) m.accel.update(accel);
        if (!ready || Math.abs(zTurn) <= LEARN_Z) m.turn.update(turn);
    }

    // Zaman damgalı en küçük kareler ile hız vektörü tahmini {vx, vy}
    private double[] estimateVelocity(Deque<double[]> samples) {
        int n = samples.size();
        double tm = 0, xm = 0, ym = 0;
        for (double[] s : samples) {
            tm += s[0];
            xm += s[1];
            ym += s[2];
        }
        tm /= n;
        xm /= n;
        ym /= n;

        double stt = 0, stx = 0, sty = 0;
        for (double[] s : samples) {
            double dt = s[0] - tm;
            stt += dt * dt;
            stx += dt * (s[1] - xm);
            sty += dt * (s[2] - ym);
        }
        if (stt < 1e-9) return null;
        return new double[] { stx / stt, sty / stt };
    }

    // b - a farkı, -180 ile 180 arasında
    private double signedAngleDiff(double a, double b) {
        double d = (b - a) % 360.0;
        if (d > 180) d -= 360;
        if (d <= -180) d += 360;
        return d;
    }

    // ---------- Yardımcı sınıflar ----------

    // Üstel ağırlıklı ortalama ve varyans (öğrenme)
    private static class Stat {
        final double minStd; // standart sapma bunun altına düşmesin
        double mean = 0;
        double var = 0;
        int count = 0;

        Stat(double minStd) {
            this.minStd = minStd;
        }

        void update(double x) {
            count++;
            double a = Math.max(1.0 / count, MIN_ALPHA);
            double d = x - mean;
            mean += a * d;
            var = (1 - a) * (var + a * d * d);
        }

        double std() {
            return Math.max(Math.sqrt(var), minStd);
        }

        double zScore(double x) {
            return (x - mean) / std();
        }

        // Çift yönlü CUSUM: değeri z-skoruna çevirir ve sapmayı biriktirir
        double sumPos = 0;
        double sumNeg = 0;

        double observe(double x) {
            double z = zScore(x);
            sumPos = Math.max(0, sumPos + z - CUSUM_K);
            sumNeg = Math.max(0, sumNeg - z - CUSUM_K);
            return z;
        }

        double cusum() {
            return Math.max(sumPos, sumNeg);
        }

        void resetCusum() {
            sumPos = 0;
            sumNeg = 0;
        }
    }

    private static class Model {
        final Deque<double[]> samples = new ArrayDeque<>(); // {zaman, x, y}
        final Stat accel = new Stat(MIN_STD_ACCEL);
        final Stat turn = new Stat(MIN_STD_TURN);
        double lastSampleTime = -1e9;
        double lastEvent = -1e9;
        double flagUntil = -1;
        boolean hasPrev = false;
        double prevSpeed, prevHeading, prevTime;
    }
}