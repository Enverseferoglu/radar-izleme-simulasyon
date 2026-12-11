// Anomali tespiti kaydı
// time: simülasyon saniyesi, feature: sapan özellik, score: z-skoru (kaç standart sapma),
// detail: ölçülen değer ve hedefin öğrendiği normal aralık
public record AnomalyEvent(double time, int targetId, String feature, double score, String detail) {
}
