package smartfood.model;

import smartfood.exception.InsufficientStockException;
import smartfood.exception.InvalidDataException;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * ABSTRACTION  : kelas abstrak yang merepresentasikan satu BATCH produk makanan.
 * ENCAPSULATION: semua atribut private, perubahan hanya lewat method yang tervalidasi.
 * Subclass wajib menentukan karakteristik kategori (suhu ideal, sensitivitas, ambang, dsb).
 */
public abstract class FoodProduct implements Reportable {

    private final String batchCode;
    private final String sku;
    private String name;
    private int quantity;
    private final double unitCost;
    private double basePrice;
    private final LocalDate expiryDate;
    private final int minStock;
    private final Supplier supplier;     // Association
    private StorageUnit storageUnit;     // Association

    protected FoodProduct(String batchCode, String sku, String name, int quantity, double unitCost,
                          double basePrice, LocalDate expiryDate, int minStock,
                          Supplier supplier, StorageUnit storageUnit) {
        requireText(batchCode, "Kode batch");
        requireText(sku, "SKU");
        requireText(name, "Nama produk");
        if (quantity < 0) throw new InvalidDataException("Jumlah stok tidak boleh negatif");
        if (unitCost <= 0) throw new InvalidDataException("Harga pokok harus lebih dari 0");
        if (basePrice < unitCost) throw new InvalidDataException("Harga jual dasar tidak boleh di bawah harga pokok");
        if (expiryDate == null) throw new InvalidDataException("Tanggal kedaluwarsa wajib diisi");
        if (minStock < 0) throw new InvalidDataException("Stok minimum tidak boleh negatif");
        if (supplier == null) throw new InvalidDataException("Pemasok wajib diisi");
        if (storageUnit == null) throw new InvalidDataException("Unit penyimpanan wajib diisi");
        this.batchCode = batchCode;
        this.sku = sku;
        this.name = name;
        this.quantity = quantity;
        this.unitCost = unitCost;
        this.basePrice = basePrice;
        this.expiryDate = expiryDate;
        this.minStock = minStock;
        this.supplier = supplier;
        this.storageUnit = storageUnit;
    }

    private static void requireText(String value, String label) {
        if (value == null || value.isBlank()) throw new InvalidDataException(label + " wajib diisi");
    }

    // ------------------------------------------------------------------
    // ABSTRACT METHODS: setiap kategori mendefinisikan aturannya sendiri
    // ------------------------------------------------------------------
    public abstract String getCategory();
    public abstract StorageCondition getRequiredCondition();
    /** Hari umur yang hilang untuk setiap 1 derajat penyimpangan suhu. */
    public abstract double getTemperatureSensitivity();
    public abstract int getCriticalThresholdDays();
    public abstract int getNearExpiryThresholdDays();
    /** Bobot kemudahan rusak (semakin besar = semakin diprioritaskan untuk dijual). */
    public abstract double getPerishabilityWeight();
    public abstract double getMaxDiscountRate();
    public abstract int getTypicalShelfLifeDays();

    // ------------------------------------------------------------------
    // TEMPLATE LOGIC (konkret, memakai method abstrak -> polymorphism)
    // ------------------------------------------------------------------
    public long daysToExpiry(LocalDate today) {
        return ChronoUnit.DAYS.between(today, expiryDate);
    }

    /** Hari umur yang hilang akibat suhu penyimpanan di luar rentang ideal. */
    public long storagePenaltyDays() {
        double dev = getRequiredCondition().deviation(storageUnit.getCurrentTemperature());
        return (long) Math.ceil(dev * getTemperatureSensitivity());
    }

    public long effectiveDaysLeft(LocalDate today) {
        return daysToExpiry(today) - storagePenaltyDays();
    }

    public FreshnessStatus getStatus(LocalDate today) {
        long eff = effectiveDaysLeft(today);
        if (eff <= 0) return FreshnessStatus.EXPIRED;
        if (eff <= getCriticalThresholdDays()) return FreshnessStatus.CRITICAL;
        if (eff <= getNearExpiryThresholdDays()) return FreshnessStatus.NEAR_EXPIRY;
        return FreshnessStatus.FRESH;
    }

    public boolean isSellable(LocalDate today) {
        return quantity > 0 && getStatus(today) != FreshnessStatus.EXPIRED;
    }

    public boolean isStoredProperly() {
        return getRequiredCondition().isWithinRange(storageUnit.getCurrentTemperature());
    }

    // ------------------------------------------------------------------
    // Mutator tervalidasi
    // ------------------------------------------------------------------
    public void reduceStock(int amount) throws InsufficientStockException {
        if (amount <= 0) throw new InvalidDataException("Jumlah pengurangan harus lebih dari 0");
        if (amount > quantity) throw new InsufficientStockException(batchCode, amount, quantity);
        quantity -= amount;
    }

    public void clearStock() { quantity = 0; }

    public void setBasePrice(double newPrice) {
        if (newPrice < unitCost) throw new InvalidDataException("Harga jual tidak boleh di bawah harga pokok");
        this.basePrice = newPrice;
    }

    public void setStorageUnit(StorageUnit unit) {
        if (unit == null) throw new InvalidDataException("Unit penyimpanan wajib diisi");
        this.storageUnit = unit;
    }

    public double stockValueAtCost() { return quantity * unitCost; }

    // ------------------------------------------------------------------
    // Getter
    // ------------------------------------------------------------------
    public String getBatchCode() { return batchCode; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public int getQuantity() { return quantity; }
    public double getUnitCost() { return unitCost; }
    public double getBasePrice() { return basePrice; }
    public LocalDate getExpiryDate() { return expiryDate; }
    public int getMinStock() { return minStock; }
    public Supplier getSupplier() { return supplier; }
    public StorageUnit getStorageUnit() { return storageUnit; }

    /** Detail tambahan khusus subclass (override). */
    public String getSpecialInfo() { return ""; }

    @Override
    public String toReportLine(LocalDate today) {
        return String.format("%-7s %-22s %-8s %4d  %s  hari-efektif %4d  %-22s %s",
                batchCode, name, getCategory(), quantity, expiryDate, effectiveDaysLeft(today),
                getStatus(today).getLabel(), storageUnit.getId());
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FoodProduct other)) return false;
        return batchCode.equals(other.batchCode);
    }

    @Override
    public int hashCode() { return Objects.hash(batchCode); }

    @Override
    public String toString() { return getCategory() + ":" + name + "(" + batchCode + ")"; }
}
