package smartfood.model;

import java.time.LocalDate;

/** INHERITANCE: produk susu & olahan. Varian UHT disimpan di suhu ruang dan lebih tahan lama. */
public class DairyProduct extends FoodProduct {
    private final boolean uht;

    public DairyProduct(String batchCode, String sku, String name, int quantity, double unitCost,
                        double basePrice, LocalDate expiryDate, int minStock,
                        Supplier supplier, StorageUnit unit, boolean uht) {
        super(batchCode, sku, name, quantity, unitCost, basePrice, expiryDate, minStock, supplier, unit);
        this.uht = uht;
    }

    public boolean isUht() { return uht; }

    @Override public String getCategory() { return "Dairy"; }
    @Override public StorageCondition getRequiredCondition() { return uht ? StorageCondition.AMBIENT : StorageCondition.CHILLED; }
    @Override public double getTemperatureSensitivity() { return uht ? 0.3 : 1.0; }
    @Override public int getCriticalThresholdDays() { return uht ? 7 : 2; }
    @Override public int getNearExpiryThresholdDays() { return uht ? 21 : 5; }
    @Override public double getPerishabilityWeight() { return uht ? 0.5 : 1.0; }
    @Override public double getMaxDiscountRate() { return 0.50; }
    @Override public int getTypicalShelfLifeDays() { return uht ? 180 : 10; }
    @Override public String getSpecialInfo() { return uht ? "UHT" : "Pasteurisasi"; }
}
