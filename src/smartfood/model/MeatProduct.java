package smartfood.model;

import java.time.LocalDate;

/** INHERITANCE: daging/ikan. Daging mentah sangat cepat rusak dan paling sensitif terhadap suhu. */
public class MeatProduct extends FoodProduct {
    private final boolean raw;

    public MeatProduct(String batchCode, String sku, String name, int quantity, double unitCost,
                       double basePrice, LocalDate expiryDate, int minStock,
                       Supplier supplier, StorageUnit unit, boolean raw) {
        super(batchCode, sku, name, quantity, unitCost, basePrice, expiryDate, minStock, supplier, unit);
        this.raw = raw;
    }

    public boolean isRaw() { return raw; }

    @Override public String getCategory() { return "Meat"; }
    @Override public StorageCondition getRequiredCondition() { return StorageCondition.CHILLED; }
    @Override public double getTemperatureSensitivity() { return 1.5; }
    @Override public int getCriticalThresholdDays() { return raw ? 2 : 1; }
    @Override public int getNearExpiryThresholdDays() { return raw ? 4 : 3; }
    @Override public double getPerishabilityWeight() { return 1.3; }
    @Override public double getMaxDiscountRate() { return 0.50; }
    @Override public int getTypicalShelfLifeDays() { return raw ? 5 : 7; }
    @Override public String getSpecialInfo() { return raw ? "Mentah" : "Olahan matang"; }
}
