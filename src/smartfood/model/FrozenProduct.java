package smartfood.model;

import java.time.LocalDate;

/** INHERITANCE: makanan beku. Sangat sensitif jika freezer bermasalah (suhu naik). */
public class FrozenProduct extends FoodProduct {

    public FrozenProduct(String batchCode, String sku, String name, int quantity, double unitCost,
                         double basePrice, LocalDate expiryDate, int minStock,
                         Supplier supplier, StorageUnit unit) {
        super(batchCode, sku, name, quantity, unitCost, basePrice, expiryDate, minStock, supplier, unit);
    }

    @Override public String getCategory() { return "Frozen"; }
    @Override public StorageCondition getRequiredCondition() { return StorageCondition.FROZEN; }
    @Override public double getTemperatureSensitivity() { return 2.0; }
    @Override public int getCriticalThresholdDays() { return 14; }
    @Override public int getNearExpiryThresholdDays() { return 45; }
    @Override public double getPerishabilityWeight() { return 0.5; }
    @Override public double getMaxDiscountRate() { return 0.30; }
    @Override public int getTypicalShelfLifeDays() { return 180; }
}
