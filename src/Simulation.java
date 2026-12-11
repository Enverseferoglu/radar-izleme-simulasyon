import java.util.List;
import java.util.Random;
import javax.swing.Timer;

public class Simulation {
    public static final double MAX_RANGE = 250.0;
    private static final int TICK_MS = 30;
    private static final double EVENT_MIN_GAP = 12.0; // İki manevra arası en az süre (sn)
    private static final double EVENT_MAX_GAP = 25.0; // En fazla süre (sn)
    private final RadarSweep sweep = new RadarSweep();

public RadarSweep getSweep() {
    return sweep;
    
}
   
private final TargetManager manager;
    private final AlertSystem alertSystem;
    private final Random random = new Random();
    private final Timer timer;

    private double speed = 1.0;
    private double elapsedSeconds = 0;
    private double nextEventTime = 8.0; // İlk manevra yaklaşık 8. saniyede
    private long lastTickNanos;

    public Simulation(TargetManager manager, AlertSystem alertSystem, Runnable onUpdate) {
        this.manager = manager;
        this.alertSystem = alertSystem;

        this.timer = new Timer(TICK_MS, e -> {
            long now = System.nanoTime();
            double realDt = (now - lastTickNanos) / 1_000_000_000.0;
            lastTickNanos = now;

            double dt = realDt * speed;
            elapsedSeconds += dt;
            manager.updateAll(dt, MAX_RANGE);
            
            maybeTriggerManeuver();
            alertSystem.analyze(manager.getTargets(), elapsedSeconds);

            onUpdate.run();
        });
    }

    public void start() {
        if (timer.isRunning()) return;
        lastTickNanos = System.nanoTime();
        timer.start();
    }

    public void stop() {
        timer.stop();
    }

    public boolean isRunning() { return timer.isRunning(); }
    public void setSpeed(double speed) { this.speed = speed; }
    public double getSpeed() { return speed; }
    public double getElapsedSeconds() { return elapsedSeconds; }

    // ---------- Senaryo olayları ----------

    // Zaman gelince rastgele bir hedefe ani manevra yaptırır
    private void maybeTriggerManeuver() {
        if (elapsedSeconds < nextEventTime) return;

        List<Target> list = manager.getTargets();
        if (!list.isEmpty()) {
            Target t = list.get(random.nextInt(list.size()));
            if (random.nextBoolean()) {
                changeSpeed(t);
            } else {
                changeCourse(t);
            }
        }
        nextEventTime = elapsedSeconds
                + EVENT_MIN_GAP + random.nextDouble() * (EVENT_MAX_GAP - EVENT_MIN_GAP);
    }

    // Hızlı hedefi yavaşlatır, yavaş hedefi hızlandırır
    private void changeSpeed(Target t) {
        double factor = t.getSpeed() < 25 ? 2.2 : 0.4;
        t.setVelocity(t.getVx() * factor, t.getVy() * factor);
    }

    // Hız vektörünü 60-120° arasında bir açıyla döndürür
    private void changeCourse(Target t) {
        double degrees = 60 + random.nextDouble() * 60;
        double angle = Math.toRadians(random.nextBoolean() ? degrees : -degrees);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double nvx = t.getVx() * cos - t.getVy() * sin;
        double nvy = t.getVx() * sin + t.getVy() * cos;
        t.setVelocity(nvx, nvy);
    }
}