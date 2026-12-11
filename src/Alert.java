// Üretilmiş tek bir uyarı kaydı
public record Alert(double time, int targetId, AlertType type, String message) {
}
