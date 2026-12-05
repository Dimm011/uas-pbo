package smartfood.model;

/** Status kesegaran produk berdasarkan sisa umur efektif. */
public enum FreshnessStatus {
    FRESH("Segar"),
    NEAR_EXPIRY("Mendekati kedaluwarsa"),
    CRITICAL("Kritis"),
    EXPIRED("Kedaluwarsa");

    private final String label;

    FreshnessStatus(String label) { this.label = label; }

    public String getLabel() { return label; }
}
