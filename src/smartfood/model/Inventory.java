package smartfood.model;

import smartfood.exception.InvalidDataException;
import smartfood.exception.ProductNotFoundException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Agregat penyimpanan seluruh batch.
 *  - COMPOSITION : Inventory membuat & memiliki StorageUnit (unit tidak ada tanpa inventory).
 *  - AGGREGATION : Inventory menampung FoodProduct dan Supplier yang dibuat di luar.
 */
public class Inventory {
    private final Map<String, StorageUnit> storageUnits = new LinkedHashMap<>();
    private final Map<String, Supplier> suppliers = new LinkedHashMap<>();
    private final Map<String, FoodProduct> batches = new LinkedHashMap<>();
    private final SalesHistory salesHistory = new SalesHistory();

    // ---- storage units (composition) ----
    public StorageUnit createStorageUnit(String id, StorageCondition type, double temperature) {
        if (storageUnits.containsKey(id)) throw new InvalidDataException("Unit penyimpanan sudah ada: " + id);
        StorageUnit unit = new StorageUnit(id, type, temperature);
        storageUnits.put(id, unit);
        return unit;
    }

    public StorageUnit getStorageUnit(String id) throws ProductNotFoundException {
        StorageUnit unit = storageUnits.get(id);
        if (unit == null) throw new ProductNotFoundException("Unit penyimpanan tidak ditemukan: " + id);
        return unit;
    }

    public Collection<StorageUnit> getStorageUnits() {
        return Collections.unmodifiableCollection(storageUnits.values());
    }

    // ---- suppliers (aggregation) ----
    public void registerSupplier(Supplier supplier) {
        suppliers.put(supplier.getName(), supplier);
    }

    public Collection<Supplier> getSuppliers() {
        return Collections.unmodifiableCollection(suppliers.values());
    }

    // ---- batches (aggregation) ----
    public void addBatch(FoodProduct product) {
        if (batches.containsKey(product.getBatchCode())) {
            throw new InvalidDataException("Kode batch sudah terdaftar: " + product.getBatchCode());
        }
        batches.put(product.getBatchCode(), product);
    }

    public FoodProduct findBatch(String batchCode) throws ProductNotFoundException {
        FoodProduct p = batches.get(batchCode);
        if (p == null) throw new ProductNotFoundException("Batch tidak ditemukan: " + batchCode);
        return p;
    }

    public FoodProduct removeBatch(String batchCode) throws ProductNotFoundException {
        FoodProduct removed = batches.remove(batchCode);
        if (removed == null) throw new ProductNotFoundException("Batch tidak ditemukan: " + batchCode);
        return removed;
    }

    public Collection<FoodProduct> getAllBatches() {
        return Collections.unmodifiableCollection(batches.values());
    }

    /** Semua batch milik SKU, diurutkan berdasarkan tanggal kedaluwarsa terdekat. */
    public List<FoodProduct> batchesBySku(String sku) {
        List<FoodProduct> result = new ArrayList<>();
        for (FoodProduct p : batches.values()) {
            if (p.getSku().equals(sku)) result.add(p);
        }
        result.sort(Comparator.comparing(FoodProduct::getExpiryDate).thenComparing(FoodProduct::getBatchCode));
        return result;
    }

    public Set<String> allSkus() {
        Set<String> skus = new LinkedHashSet<>();
        for (FoodProduct p : batches.values()) skus.add(p.getSku());
        return skus;
    }

    public SalesHistory getSalesHistory() { return salesHistory; }
}
