import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class TargetManager {
    private final List<Target> targets = new ArrayList<>();
    private int nextId = 1;

    public Target addTarget(double x, double y) {
        return addTarget(x, y, 0, 0);
    }

    public Target addTarget(double x, double y, double vx, double vy) {
        Target t = new Target(nextId++, x, y, vx, vy);
        targets.add(t);
        return t;
    }

    public void createSampleTargets() {
        addTarget(120, 80, -12, 6);
        addTarget(200, 150, -15, -10);
        addTarget(90, 210, 20, -8);
    }

    // Tüm hedefleri dt saniye kadar ilerletir
    public void updateAll(double dt, double maxRange) {
        for (Target t : targets) {
            t.update(dt, maxRange);
        }
    }

    public List<Target> getTargets() {
        return Collections.unmodifiableList(targets);
    }

    public int getCount() {
        return targets.size();
    }
}
