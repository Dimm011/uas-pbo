package smartfood.model;

import java.time.LocalDate;

/** INHERITANCE: bahan kering/kemasan (mie, biskuit, sereal). Paling tahan lama & tidak sensitif suhu. */
public class DryGoodsProduct extends FoodProduct {

    public DryGoodsProduct(String batchCode, String sku, String name, int quantity, double unitCost,
                           double basePrice, LocalDate expiryDate, int minStock,
                           Supplier supplier, StorageUnit unit) {
        super(batchCode, sku, name, quantity, unitCost, basePrice, expiryDate, minStock, supplier, unit);
    }

    @Override public String getCategory() { return "DryGoods"; }
    @Override public StorageCondition getRequiredCondition() { return StorageCondition.AMBIENT; }
    @Override public double getTemperatureSensitivity() { return 0.1; }
    @Override public int getCriticalThresholdDays() { return 14; }
    @Override public int getNearExpiryThresholdDays() { return 45; }
    @Override public double getPerishabilityWeight() { return 0.3; }
    @Override public double getMaxDiscountRate() { return 0.30; }
    @Override public int getTypicalShelfLifeDays() { return 365; }
}
