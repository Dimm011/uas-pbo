package smartfood.service;

import smartfood.exception.ExpiredProductException;
import smartfood.exception.InsufficientStockException;
import smartfood.exception.InvalidDataException;
import smartfood.exception.ProductNotFoundException;
import smartfood.model.FoodProduct;
import smartfood.model.Inventory;
import smartfood.model.SaleLine;
import smartfood.model.SaleReceipt;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Proses penjualan dengan FEFO dan harga diskon dinamis. */
public class SalesService {
    private final Inventory inventory;
    private final PriorityService priorityService;
    private final DiscountCalculator discountCalculator;
    private int receiptCounter = 0;

    public SalesService(Inventory inventory, PriorityService priorityService, DiscountCalculator discountCalculator) {
        this.inventory = inventory;
        this.priorityService = priorityService;
        this.discountCalculator = discountCalculator;
    }

    /** Menjual berdasarkan SKU; batch dengan umur efektif terpendek dijual lebih dulu. */
    public SaleReceipt sellBySku(String sku, int quantity, LocalDate today)
            throws ProductNotFoundException, InsufficientStockException {
        if (quantity <= 0) throw new InvalidDataException("Jumlah penjualan harus lebih dari 0");
        List<FoodProduct> batches = inventory.batchesBySku(sku);
        if (batches.isEmpty()) throw new ProductNotFoundException("SKU tidak ditemukan: " + sku);

        List<FoodProduct> sellable = new ArrayList<>();
        int available = 0;
        for (FoodProduct b : batches) {
            if (b.isSellable(today)) {
                sellable.add(b);
                available += b.getQuantity();
            }
        }
        if (available < quantity) throw new InsufficientStockException(sku, quantity, available);

        sellable.sort(priorityService.fefoComparator(today));
        List<SaleLine> lines = new ArrayList<>();
        int remaining = quantity;
        for (FoodProduct b : sellable) {
            if (remaining == 0) break;
            int take = Math.min(remaining, b.getQuantity());
            lines.add(makeLine(b, take, today));
            b.reduceStock(take);
            remaining -= take;
        }
        inventory.getSalesHistory().addRecord(sku, today, quantity);
        return new SaleReceipt(nextReceiptNo(), today, lines);
    }

    /** Menjual dari batch tertentu; ditolak bila kedaluwarsa. */
    public SaleReceipt sellBatch(String batchCode, int quantity, LocalDate today)
            throws ProductNotFoundException, ExpiredProductException, InsufficientStockException {
        if (quantity <= 0) throw new InvalidDataException("Jumlah penjualan harus lebih dari 0");
        FoodProduct b = inventory.findBatch(batchCode);
        if (!b.isSellable(today) && b.getQuantity() > 0) {
            throw new ExpiredProductException(b.getBatchCode(), b.getExpiryDate());
        }
        if (quantity > b.getQuantity()) {
            throw new InsufficientStockException(batchCode, quantity, b.getQuantity());
        }
        SaleLine line = makeLine(b, quantity, today);
        b.reduceStock(quantity);
        inventory.getSalesHistory().addRecord(b.getSku(), today, quantity);
        return new SaleReceipt(nextReceiptNo(), today, List.of(line));
    }

    private SaleLine makeLine(FoodProduct b, int qty, LocalDate today) {
        double price = discountCalculator.finalPrice(b, today);
        return new SaleLine(b.getBatchCode(), b.getName(), qty, b.getBasePrice(), price,
                discountCalculator.effectiveDiscountRate(b, today));
    }

    public int getReceiptCounter() { return receiptCounter; }
    public void setReceiptCounter(int receiptCounter) {
        if (receiptCounter < 0) throw new InvalidDataException("Receipt counter tidak boleh negatif");
        this.receiptCounter = receiptCounter;
    }

    private String nextReceiptNo() {
        receiptCounter++;
        return String.format("TRX-%04d", receiptCounter);
    }
}
