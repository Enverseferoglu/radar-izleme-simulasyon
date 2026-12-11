import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Stroke;

public class RadarZone {
    public enum Kind {
        SAFE("Güvenli Bölge"),
        RISK("Riskli Bölge");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public enum Shape {
        CIRCLE,
        RECTANGLE
    }

    private final String name;
    private final Kind kind;
    private final Shape shape;
    // Daire için: merkez (x1, y1), yarıçap = Math.hypot(x2 - x1, y2 - y1)
    // Dikdörtgen için: (x1, y1) ve (x2, y2) köşeleri (radar koordinatında)
    private double x1;
    private double y1;
    private double x2;
    private double y2;

    public RadarZone(String name, Kind kind, Shape shape, double x1, double y1, double x2, double y2) {
        this.name = name;
        this.kind = kind;
        this.shape = shape;
        this.x1 = x1;
        this.y1 = y1;
        this.x2 = x2;
        this.y2 = y2;
    }

    public String getName() { return name; }
    public Kind getKind() { return kind; }
    public Shape getShape() { return shape; }
    public double getX1() { return x1; }
    public double getY1() { return y1; }
    public double getX2() { return x2; }
    public double getY2() { return y2; }

    public void updateEnd(double x2, double y2) {
        this.x2 = x2;
        this.y2 = y2;
    }

    public double getCenterX() {
        if (shape == Shape.CIRCLE) return x1;
        return (x1 + x2) / 2.0;
    }

    public double getCenterY() {
        if (shape == Shape.CIRCLE) return y1;
        return (y1 + y2) / 2.0;
    }

    public double getRadius() {
        if (shape == Shape.CIRCLE) {
            return Math.hypot(x2 - x1, y2 - y1);
        }
        double w = Math.abs(x2 - x1);
        double h = Math.abs(y2 - y1);
        return Math.hypot(w, h) / 2.0;
    }

    public boolean contains(double px, double py) {
        if (shape == Shape.CIRCLE) {
            return Math.hypot(px - x1, py - y1) <= getRadius();
        }
        double minX = Math.min(x1, x2);
        double maxX = Math.max(x1, x2);
        double minY = Math.min(y1, y2);
        double maxY = Math.max(y1, y2);
        return px >= minX && px <= maxX && py >= minY && py <= maxY;
    }

    // Hedefin bölge merkezine uzaklığı
    public double distanceToCenter(double px, double py) {
        return Math.hypot(getCenterX() - px, getCenterY() - py);
    }

    // Ekran (piksel) <-> Radar koordinat dönüşümleri
    public static double screenToRadarX(int sx, int width, double maxRange) {
        int maxR = Math.min(width, width) / 2 - 40;
        double scale = maxR / maxRange;
        return (sx - width / 2.0) / scale;
    }

    public static double screenToRadar(int screenCoord, int center, double scale) {
        return (screenCoord - center) / scale;
    }

    public void draw(Graphics2D g2, double scale, int width, int height, boolean preview) {
        int cx = width / 2;
        int cy = height / 2;

        Color base = (kind == Kind.SAFE)
                ? new Color(0, 220, 120)
                : new Color(255, 70, 70);

        int fillAlpha = preview ? 25 : 42;
        int borderAlpha = preview ? 160 : 210;

        Stroke oldStroke = g2.getStroke();
        g2.setStroke(new java.awt.BasicStroke(preview ? 1.5f : 2f));

        if (shape == Shape.CIRCLE) {
            int rPx = (int) Math.round(getRadius() * scale);
            int sx = (int) Math.round(cx + x1 * scale);
            int sy = (int) Math.round(cy - y1 * scale);

            g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), fillAlpha));
            g2.fillOval(sx - rPx, sy - rPx, 2 * rPx, 2 * rPx);

            g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), borderAlpha));
            g2.drawOval(sx - rPx, sy - rPx, 2 * rPx, 2 * rPx);
            g2.drawString(name, sx - 28, sy - rPx - 5);
        } else {
            int sx1 = (int) Math.round(cx + Math.min(x1, x2) * scale);
            int sy1 = (int) Math.round(cy - Math.max(y1, y2) * scale);
            int sw = (int) Math.round(Math.abs(x2 - x1) * scale);
            int sh = (int) Math.round(Math.abs(y2 - y1) * scale);

            g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), fillAlpha));
            g2.fillRect(sx1, sy1, sw, sh);

            g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), borderAlpha));
            g2.drawRect(sx1, sy1, sw, sh);
            g2.drawString(name, sx1 + 4, sy1 - 5);
        }

        g2.setStroke(oldStroke);
    }
}