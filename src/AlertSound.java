import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

public class AlertSound {
    private static final float SAMPLE_RATE = 44100f;

    // Sesler sırayla çalınır, arayüzü dondurmaz
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r);
        t.setDaemon(true); // Program kapanınca takılı kalmasın
        return t;
    });

    private volatile boolean enabled = true;

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void play(AlertType type) {
        if (!enabled) return;

        executor.submit(() -> {
            switch (type) {
                case CRITICAL_ZONE -> {
                    tone(1000, 150);
                    pause(80);
                    tone(1000, 150);
                }
                default -> tone(600, 200);
            }
        });
    }

    // Belirli frekansta (Hz) ve sürede (ms) sinüs dalgası çalar
    private void tone(double frequency, int millis) {
        try {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, 8, 1, true, false);
            try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
                line.open(format);
                line.start();

                int samples = (int) (SAMPLE_RATE * millis / 1000);
                byte[] buffer = new byte[samples];
                for (int i = 0; i < samples; i++) {
                    double angle = 2.0 * Math.PI * i * frequency / SAMPLE_RATE;
                    // Başta ve sonda kısa yumuşatma: "tık" sesini önler
                    double fade = Math.min(1.0, Math.min(i, samples - i) / 200.0);
                    buffer[i] = (byte) (Math.sin(angle) * 80 * fade);
                }
                line.write(buffer, 0, buffer.length);
                line.drain();
            }
        } catch (Exception e) {
            // Ses cihazı açılamazsa sistem bip sesine düş
            java.awt.Toolkit.getDefaultToolkit().beep();
        }
    }

    private void pause(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
