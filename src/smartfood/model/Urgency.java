package smartfood.model;

/** Tingkat urgensi rekomendasi pengadaan ulang. */
public enum Urgency {
    HIGH("TINGGI"),
    MEDIUM("SEDANG");

    private final String label;

    Urgency(String label) { this.label = label; }

    public String getLabel() { return label; }
}
