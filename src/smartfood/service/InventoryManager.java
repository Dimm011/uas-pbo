package smartfood.service;

import smartfood.exception.InsufficientStockException;
import smartfood.exception.ExpiredProductException;
import smartfood.exception.ProductNotFoundException;
import smartfood.model.FoodProduct;
import smartfood.model.FreshnessStatus;
import smartfood.model.Inventory;
import smartfood.model.LossRecord;
import smartfood.model.LossReport;
import smartfood.model.ReorderRecommendation;
import smartfood.model.SaleReceipt;
import smartfood.model.StorageUnit;
import smartfood.strategy.DiscountStrategy;
import smartfood.strategy.DynamicDiscountStrategy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * FACADE: satu pintu untuk seluruh fitur sistem. UI (Main) hanya berinteraksi dengan kelas ini.
 * Waktu sistem (today) dapat dimajukan untuk SIMULASI.
 */
public class InventoryManager {
    private final Inventory inventory = new Inventory();
    private final PriorityService priorityService = new PriorityService();
    private final DiscountCalculator discountCalculator = new DiscountCalculator(new DynamicDiscountStrategy());
    private final DemandEstimator demandEstimator;
    private final SellThroughProjector projector = new SellThroughProjector();
    private final SalesService salesService;
    private final ReorderAdvisor reorderAdvisor;
    private final LossCalculator lossCalculator;
    private final List<LossRecord> disposalLog = new ArrayList<>();
    private LocalDate today;

    public InventoryManager(LocalDate startDate) {
        this.today = startDate;
        this.demandEstimator = new DemandEstimator(inventory.getSalesHistory(), 14);
        this.salesService = new SalesService(inventory, priorityService, discountCalculator);
        this.reorderAdvisor = new ReorderAdvisor(inventory, demandEstimator, projector);
        this.lossCalculator = new LossCalculator(inventory, demandEstimator, projector, discountCalculator);
    }

    // ---------- waktu simulasi ----------
    public LocalDate getToday() { return today; }
    public void setToday(LocalDate today) {
        if (today == null) throw new IllegalArgumentException("Tanggal tidak boleh null");
        this.today = today;
    }
    public void advanceDays(int days) {
        if (days < 0) throw new IllegalArgumentException("Hari tidak boleh negatif");
        today = today.plusDays(days);
    }

    // ---------- akses komponen ----------
    public Inventory getInventory() { return inventory; }
    public DiscountCalculator getDiscountCalculator() { return discountCalculator; }
    public PriorityService getPriorityService() { return priorityService; }
    public SalesService getSalesService() { return salesService; }
    public List<LossRecord> getDisposalLog() { return Collections.unmodifiableList(disposalLog); }
    public void restoreDisposalRecord(LossRecord record) {
        if (record != null) disposalLog.add(record);
    }

    // ---------- fitur ----------
    public void addBatch(FoodProduct p) { inventory.addBatch(p); }

    public FoodProduct removeBatch(String batchCode) throws ProductNotFoundException {
        return inventory.removeBatch(batchCode);
    }

    public void setStorageTemperature(String unitId, double temperature) throws ProductNotFoundException {
        inventory.getStorageUnit(unitId).setCurrentTemperature(temperature);
    }

    public void setDiscountStrategy(DiscountStrategy strategy) { discountCalculator.setStrategy(strategy); }

    public List<FoodProduct> sellingPriority() {
        return priorityService.sellingPriorityList(inventory.getAllBatches(), today);
    }

    public double priceNow(FoodProduct p) { return discountCalculator.finalPrice(p, today); }

    public SaleReceipt sell(String sku, int qty) throws ProductNotFoundException, InsufficientStockException {
        return salesService.sellBySku(sku, qty, today);
    }

    public SaleReceipt sellBatch(String batchCode, int qty)
            throws ProductNotFoundException, ExpiredProductException, InsufficientStockException {
        return salesService.sellBatch(batchCode, qty, today);
    }

    public List<ReorderRecommendation> reorderRecommendations() { return reorderAdvisor.recommend(today); }

    public LossReport lossReport() { return lossCalculator.calculate(today); }

    /** Menghapus stok kedaluwarsa dari gudang dan mencatat kerugian riil. Mengembalikan total nilai. */
    public double disposeExpired() {
        double total = 0;
        for (FoodProduct p : inventory.getAllBatches()) {
            if (p.getQuantity() > 0 && p.getStatus(today) == FreshnessStatus.EXPIRED) {
                double value = p.stockValueAtCost();
                disposalLog.add(new LossRecord(p.getBatchCode(), p.getName(), p.getQuantity(), value, today));
                total += value;
                p.clearStock();
            }
        }
        return total;
    }

    /** Peringatan: suhu penyimpanan menyimpang & batch bermasalah. */
    public List<String> alerts() {
        List<String> alerts = new ArrayList<>();
        for (StorageUnit u : inventory.getStorageUnits()) {
            if (!u.getType().isWithinRange(u.getCurrentTemperature())) {
                alerts.add(String.format("SUHU ABNORMAL: %s %.1f C (ideal %.0f s/d %.0f C)", u.getId(),
                        u.getCurrentTemperature(), u.getType().getMinTemp(), u.getType().getMaxTemp()));
            }
        }
        for (FoodProduct p : inventory.getAllBatches()) {
            if (p.getQuantity() == 0) continue;
            FreshnessStatus s = p.getStatus(today);
            if (s == FreshnessStatus.EXPIRED) {
                alerts.add("KEDALUWARSA: " + p.getName() + " (" + p.getBatchCode() + ") qty " + p.getQuantity()
                        + " -> segera dibuang");
            } else if (s == FreshnessStatus.CRITICAL) {
                alerts.add("KRITIS: " + p.getName() + " (" + p.getBatchCode() + ") sisa efektif "
                        + p.effectiveDaysLeft(today) + " hari");
            }
        }
        return alerts;
    }

    public Map<FreshnessStatus, Integer> statusSummary() {
        Map<FreshnessStatus, Integer> map = new EnumMap<>(FreshnessStatus.class);
        for (FreshnessStatus s : FreshnessStatus.values()) map.put(s, 0);
        for (FoodProduct p : inventory.getAllBatches()) {
            if (p.getQuantity() > 0) map.merge(p.getStatus(today), p.getQuantity(), Integer::sum);
        }
        return map;
    }

    public double totalStockValue() {
        return inventory.getAllBatches().stream().mapToDouble(FoodProduct::stockValueAtCost).sum();
    }
}
