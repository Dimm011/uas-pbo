package smartfood.storage;

import smartfood.app.DemoData;
import smartfood.model.FoodProduct;
import smartfood.model.LossRecord;
import smartfood.model.SaleReceipt;
import smartfood.model.StorageUnit;
import smartfood.model.Supplier;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Implementasi cadangan berbasis memori (tanpa koneksi database) untuk pengujian atau fallback offline.
 */
public class InMemoryInventoryRepository implements InventoryRepository {
    private final String statusMessage;

    public InMemoryInventoryRepository() {
        this("Mode In-Memory aktif (data tidak disimpan permanen).");
    }

    public InMemoryInventoryRepository(String statusMessage) {
        this.statusMessage = statusMessage;
    }

    @Override
    public boolean isDatabaseConnected() {
        return false;
    }

    @Override
    public String getStorageMode() {
        return "In-Memory (Fallback)";
    }

    @Override
    public String getStatusMessage() {
        return statusMessage;
    }

    @Override
    public LoadedState loadOrSeed(LocalDate defaultDate) {
        return new LoadedState(DemoData.load(defaultDate), new ArrayList<>(), 1, 1);
    }

    @Override
    public void saveAppState(LocalDate today, String activeStrategy, int receiptCounter, int batchSeq, int restockSeq) { }

    @Override
    public void saveStorageUnit(StorageUnit unit) { }

    @Override
    public void updateStorageTemperature(String unitId, double temperature) { }

    @Override
    public void saveSupplier(Supplier supplier) { }

    @Override
    public void saveBatch(FoodProduct product) { }

    @Override
    public void updateBatch(FoodProduct product) { }

    @Override
    public void deleteBatch(String batchCode) { }

    @Override
    public void saveSale(SaleReceipt receipt, String skuSold, int totalQtySold, List<FoodProduct> updatedBatches, int receiptCounter) { }

    @Override
    public void saveDisposal(List<LossRecord> newRecords, List<FoodProduct> disposedBatches) { }

    @Override
    public LoadedState resetToDemo(LocalDate initialDate) {
        return loadOrSeed(initialDate);
    }
}
