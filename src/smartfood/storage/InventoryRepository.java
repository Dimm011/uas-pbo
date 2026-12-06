package smartfood.storage;

import smartfood.model.FoodProduct;
import smartfood.model.LossRecord;
import smartfood.model.SaleReceipt;
import smartfood.model.StorageUnit;
import smartfood.model.Supplier;
import smartfood.service.InventoryManager;

import java.time.LocalDate;
import java.util.List;

/**
 * Abstraksi penyimpanan data inventaris (Repository Pattern).
 * Memungkinkan pergantian antara MySQL JDBC dan In-Memory tanpa mengubah logika bisnis OOP.
 */
public interface InventoryRepository {

    record LoadedState(InventoryManager manager, List<SaleReceipt> receipts, int batchSeq, int restockSeq) { }

    boolean isDatabaseConnected();

    String getStorageMode();

    String getStatusMessage();

    LoadedState loadOrSeed(LocalDate defaultDate);

    void saveAppState(LocalDate today, String activeStrategy, int receiptCounter, int batchSeq, int restockSeq);

    void saveStorageUnit(StorageUnit unit);

    void updateStorageTemperature(String unitId, double temperature);

    void saveSupplier(Supplier supplier);

    void saveBatch(FoodProduct product);

    void updateBatch(FoodProduct product);

    void deleteBatch(String batchCode);

    void saveSale(SaleReceipt receipt, String skuSold, int totalQtySold, List<FoodProduct> updatedBatches, int receiptCounter);

    void saveDisposal(List<LossRecord> newRecords, List<FoodProduct> disposedBatches);

    LoadedState resetToDemo(LocalDate initialDate);
}
