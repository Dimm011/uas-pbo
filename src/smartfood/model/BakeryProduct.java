package smartfood.model;

import java.time.LocalDate;

/** INHERITANCE: roti & kue. Tanpa pengawet = umur sangat pendek, diskon maksimum paling besar. */
public class BakeryProduct extends FoodProduct {
    private final boolean withPreservative;

    public BakeryProduct(String batchCode, String sku, String name, int quantity, double unitCost,
                         double basePrice, LocalDate expiryDate, int minStock,
                         Supplier supplier, StorageUnit unit, boolean withPreservative) {
        super(batchCode, sku, name, quantity, unitCost, basePrice, expiryDate, minStock, supplier, unit);
        this.withPreservative = withPreservative;
    }

    public boolean hasPreservative() { return withPreservative; }

    @Override public String getCategory() { return "Bakery"; }
    @Override public StorageCondition getRequiredCondition() { return StorageCondition.AMBIENT; }
    @Override public double getTemperatureSensitivity() { return withPreservative ? 0.15 : 0.4; }
    @Override public int getCriticalThresholdDays() { return withPreservative ? 1 : 3; }
    @Override public int getNearExpiryThresholdDays() { return withPreservative ? 2 : 6; }
    @Override public double getPerishabilityWeight() { return 1.2; }
    @Override public double getMaxDiscountRate() { return 0.60; }
    @Override public int getTypicalShelfLifeDays() { return withPreservative ? 10 : 3; }
    @Override public String getSpecialInfo() { return withPreservative ? "Berpengawet" : "Tanpa pengawet"; }
}
