package smartfood.model;

/** Jenis kondisi penyimpanan beserta rentang suhu idealnya (derajat Celsius). */
public enum StorageCondition {
    AMBIENT("Suhu ruang", 15, 30),
    CHILLED("Chiller", 0, 5),
    FROZEN("Freezer", -25, -15);

    private final String label;
    private final double minTemp;
    private final double maxTemp;

    StorageCondition(String label, double minTemp, double maxTemp) {
        this.label = label;
        this.minTemp = minTemp;
        this.maxTemp = maxTemp;
    }

    public String getLabel() { return label; }
    public double getMinTemp() { return minTemp; }
    public double getMaxTemp() { return maxTemp; }

    /** Selisih (derajat) suhu aktual terhadap rentang ideal; 0 jika masih dalam rentang. */
    public double deviation(double temperature) {
        if (temperature < minTemp) return minTemp - temperature;
        if (temperature > maxTemp) return temperature - maxTemp;
        return 0;
    }

    public boolean isWithinRange(double temperature) {
        return deviation(temperature) == 0;
    }

    public double defaultTemperature() {
        return (minTemp + maxTemp) / 2;
    }
}
