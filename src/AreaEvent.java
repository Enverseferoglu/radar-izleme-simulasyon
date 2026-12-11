// Korunan alana giriş veya çıkış kaydı
// time: simülasyon saniyesi, stayedSeconds: çıkışta alanda kalma süresi (girişte 0)
public record AreaEvent(double time, String areaName, int targetId, boolean entered, double stayedSeconds) {
}