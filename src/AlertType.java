public enum AlertType {
    SPEED_CHANGE("Ani hız değişimi"),
    COURSE_CHANGE("Ani rota değişimi"),
    CRITICAL_ZONE("Kritik bölgeye giriş");

    private final String description;

    AlertType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
