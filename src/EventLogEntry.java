import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public record EventLogEntry(String wallClockTime, double simTime, String message) {
    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static EventLogEntry now(double simTime, String message) {
        return new EventLogEntry(LocalTime.now().format(CLOCK_FMT), simTime, message);
    }

    public String formatLine() {
        return String.format("%s - %s", wallClockTime, message);
    }
}
