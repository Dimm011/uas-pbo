package smartfood.test;

import smartfood.exception.ExpiredProductException;
import smartfood.exception.InsufficientStockException;
import smartfood.exception.InvalidDataException;
import smartfood.exception.ProductNotFoundException;
import smartfood.model.BakeryProduct;
import smartfood.model.DairyProduct;
import smartfood.model.DryGoodsProduct;
import smartfood.model.FoodProduct;
import smartfood.model.FreshnessStatus;
import smartfood.model.FrozenProduct;
import smartfood.model.LossReport;
import smartfood.model.MeatProduct;
import smartfood.model.ReorderRecommendation;
import smartfood.model.SaleReceipt;
import smartfood.model.StorageCondition;
import smartfood.model.StorageUnit;
import smartfood.model.Supplier;
import smartfood.model.Urgency;
import smartfood.service.InventoryManager;
import smartfood.strategy.AggressiveDiscountStrategy;
import smartfood.strategy.DynamicDiscountStrategy;
import smartfood.strategy.NoDiscountStrategy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pengujian otomatis tanpa framework eksternal (17 skenario).
 * Jalankan: java -cp out smartfood.test.TestRunner
 */
public class TestRunner {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 2);

    @FunctionalInterface
    private interface Scenario { void run() throws Exception; }

    // ---------------- fixture ----------------
    private static final Supplier SUP = new Supplier("Pemasok Uji", 2);

    private static InventoryManager newManager() {
        InventoryManager m = new InventoryManager(TODAY);
        m.getInventory().createStorageUnit("CH", StorageCondition.CHILLED, 3.0);
        m.getInventory().createStorageUnit("FZ", StorageCondition.FROZEN, -20.0);
        m.getInventory().createStorageUnit("RM", StorageCondition.AMBIENT, 25.0);
        return m;
    }

    private static StorageUnit unit(InventoryManager m, String id) throws ProductNotFoundException {
        return m.getInventory().getStorageUnit(id);
    }

    private static DairyProduct milk(InventoryManager m, String code, int qty, int daysToExpiry) throws Exception {
        return new DairyProduct(code, "DAI-T", "Susu Uji", qty, 14000, 18000, TODAY.plusDays(daysToExpiry), 0, SUP, unit(m, "CH"), false);
    }

    private static void addHistory(InventoryManager m, String sku, int perDay) {
        for (int i = 1; i <= 14; i++) m.getInventory().getSalesHistory().addRecord(sku, TODAY.minusDays(i), perDay);
    }

    // ---------------- assertions ----------------
    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static void eq(Object expected, Object actual, String msg) {
        if (!expected.equals(actual)) throw new AssertionError(msg + " | diharapkan=" + expected + ", aktual=" + actual);
    }

    private static <T extends Throwable> void throwsEx(Class<T> type, Scenario s) {
        try {
            s.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) return;
            throw new AssertionError("Exception salah: diharapkan " + type.getSimpleName() + ", aktual " + t.getClass().getSimpleName());
        }
        throw new AssertionError("Diharapkan " + type.getSimpleName() + " tetapi tidak ada exception");
    }

    public static void main(String[] args) {
        Map<String, Scenario> tests = new LinkedHashMap<>();

        tests.put("T01 Klasifikasi status kesegaran (Segar/Mendekati/Kritis/Kedaluwarsa)", () -> {
            InventoryManager m = newManager();
            eq(FreshnessStatus.FRESH, milk(m, "a", 1, 9).getStatus(TODAY), "9 hari = segar");
            eq(FreshnessStatus.NEAR_EXPIRY, milk(m, "b", 1, 4).getStatus(TODAY), "4 hari = mendekati");
            eq(FreshnessStatus.CRITICAL, milk(m, "c", 1, 2).getStatus(TODAY), "2 hari = kritis");
            eq(FreshnessStatus.EXPIRED, milk(m, "d", 1, 0).getStatus(TODAY), "hari-H = kedaluwarsa");
            eq(FreshnessStatus.EXPIRED, milk(m, "e", 1, -3).getStatus(TODAY), "lewat = kedaluwarsa");
        });

        tests.put("T02 Kondisi penyimpanan buruk memangkas umur efektif", () -> {
            InventoryManager m = newManager();
            StorageUnit bad = m.getInventory().createStorageUnit("CH-BAD", StorageCondition.CHILLED, 8.0); // +3 C
            DairyProduct good = milk(m, "g", 10, 6);
            DairyProduct poor = new DairyProduct("p", "DAI-T", "Susu Uji", 10, 14000, 18000, TODAY.plusDays(6), 0, SUP, bad, false);
            eq(6L, good.effectiveDaysLeft(TODAY), "suhu normal tanpa penalti");
            eq(3L, poor.effectiveDaysLeft(TODAY), "penalti ceil(3 x 1.0) = 3 hari");
            check(!poor.isStoredProperly() && good.isStoredProperly(), "deteksi penyimpanan tidak layak");
        });

        tests.put("T03 Polimorfisme: kategori berbeda -> aturan berbeda", () -> {
            InventoryManager m = newManager();
            FoodProduct meat = new MeatProduct("m", "M", "Ayam", 1, 1000, 2000, TODAY.plusDays(3), 0, SUP, unit(m, "CH"), true);
            FoodProduct dry = new DryGoodsProduct("d", "D", "Mie", 1, 1000, 2000, TODAY.plusDays(3), 0, SUP, unit(m, "RM"));
            FoodProduct frozen = new FrozenProduct("f", "F", "Nugget", 1, 1000, 2000, TODAY.plusDays(3), 0, SUP, unit(m, "FZ"));
            List<FoodProduct> list = List.of(meat, dry, frozen);
            eq(FreshnessStatus.NEAR_EXPIRY, meat.getStatus(TODAY), "daging 3 hari = mendekati");
            eq(FreshnessStatus.CRITICAL, dry.getStatus(TODAY), "kering 3 hari = kritis (ambang 14)");
            check(list.stream().map(FoodProduct::getCategory).distinct().count() == 3, "3 kategori berbeda");
            check(meat.getPerishabilityWeight() > dry.getPerishabilityWeight(), "daging lebih mudah rusak");
        });

        tests.put("T04 Prioritas penjualan: skor tertinggi di depan, expired dikeluarkan", () -> {
            InventoryManager m = newManager();
            m.addBatch(milk(m, "far", 50, 9));
            m.addBatch(milk(m, "near", 50, 2));
            m.addBatch(milk(m, "dead", 50, -1));
            List<FoodProduct> q = m.sellingPriority();
            eq(2, q.size(), "expired tidak masuk antrean");
            eq("near", q.get(0).getBatchCode(), "yang paling dekat expired di depan");
            check(m.getPriorityService().priorityScore(q.get(0), TODAY) > m.getPriorityService().priorityScore(q.get(1), TODAY), "skor menurun");
        });

        tests.put("T05 Produk segar tidak mendapat diskon", () -> {
            InventoryManager m = newManager();
            FoodProduct p = milk(m, "f", 10, 9);
            eq(18000.0, m.priceNow(p), "harga = harga dasar");
        });

        tests.put("T06 Diskon dinamis membesar saat mendekati kedaluwarsa (monoton)", () -> {
            InventoryManager m = newManager();
            double prev = Double.MAX_VALUE;
            for (int days = 5; days >= 1; days--) {
                double price = m.priceNow(milk(m, "x" + days, 10, days));
                check(price <= prev, "harga tidak boleh naik saat makin dekat expired (hari " + days + ")");
                prev = price;
            }
            check(prev < 18000, "harga akhir lebih rendah dari harga dasar");
        });

        tests.put("T07 Harga diskon tidak pernah di bawah batas 60% harga pokok", () -> {
            InventoryManager m = newManager();
            m.setDiscountStrategy(new AggressiveDiscountStrategy());
            FoodProduct tight = new BakeryProduct("t", "B", "Roti Tipis Margin", 10, 10000, 10500,
                    TODAY.plusDays(1), 0, SUP, unit(m, "RM"), false);
            check(m.priceNow(tight) >= 10000 * 0.6, "harga >= floor");
            eq(6000.0, m.priceNow(tight), "tepat di floor Rp6.000");
        });

        tests.put("T08 Strategi diskon dapat ditukar saat runtime (Strategy Pattern)", () -> {
            InventoryManager m = newManager();
            FoodProduct p = milk(m, "s", 10, 2);
            m.setDiscountStrategy(new NoDiscountStrategy());
            double none = m.priceNow(p);
            m.setDiscountStrategy(new DynamicDiscountStrategy());
            double dyn = m.priceNow(p);
            m.setDiscountStrategy(new AggressiveDiscountStrategy());
            double agg = m.priceNow(p);
            check(none > dyn && dyn > agg, "harga: tanpa > dinamis > agresif");
        });

        tests.put("T09 Penjualan FEFO lintas batch & stok berkurang benar", () -> {
            InventoryManager m = newManager();
            m.addBatch(milk(m, "old", 5, 2));
            m.addBatch(milk(m, "new", 10, 8));
            SaleReceipt r = m.sell("DAI-T", 8);
            eq(2, r.lines().size(), "terbagi 2 batch");
            eq("old", r.lines().get(0).batchCode(), "batch terdekat expired dijual dulu");
            eq(0, m.getInventory().findBatch("old").getQuantity(), "batch old habis");
            eq(7, m.getInventory().findBatch("new").getQuantity(), "batch new tersisa 7");
            check(r.totalDiscount() > 0, "batch old mendapat diskon");
        });

        tests.put("T10 Stok tidak cukup -> InsufficientStockException & stok tak berubah", () -> {
            InventoryManager m = newManager();
            m.addBatch(milk(m, "b1", 5, 8));
            throwsEx(InsufficientStockException.class, () -> m.sell("DAI-T", 6));
            eq(5, m.getInventory().findBatch("b1").getQuantity(), "stok tidak berubah saat gagal");
        });

        tests.put("T11 Menjual batch kedaluwarsa -> ExpiredProductException", () -> {
            InventoryManager m = newManager();
            m.addBatch(milk(m, "dead", 5, -1));
            throwsEx(ExpiredProductException.class, () -> m.sellBatch("dead", 1));
            throwsEx(ProductNotFoundException.class, () -> m.sellBatch("tidak-ada", 1));
        });

        tests.put("T12 Validasi data: qty negatif / harga jual < pokok -> InvalidDataException", () -> {
            InventoryManager m = newManager();
            StorageUnit ch = unit(m, "CH");
            throwsEx(InvalidDataException.class, () -> new DairyProduct("x", "S", "N", -1, 1000, 2000, TODAY.plusDays(3), 0, SUP, ch, false));
            throwsEx(InvalidDataException.class, () -> new DairyProduct("x", "S", "N", 1, 3000, 2000, TODAY.plusDays(3), 0, SUP, ch, false));
            throwsEx(InvalidDataException.class, () -> m.addBatch(milkDup(m)));  // kode batch duplikat
        });

        tests.put("T13 Rekomendasi pengadaan ulang saat stok di bawah titik pesan", () -> {
            InventoryManager m = newManager();
            m.addBatch(milk(m, "low", 10, 9));
            addHistory(m, "DAI-T", 10);
            List<ReorderRecommendation> recs = m.reorderRecommendations();
            eq(1, recs.size(), "ada 1 rekomendasi");
            eq(80, recs.get(0).recommendedQty(), "ceil(10x(2+7)) - 10 = 80");
            eq(Urgency.HIGH, recs.get(0).urgency(), "stok 10 <= 10x2 -> TINGGI");
        });

        tests.put("T14 Tidak ada rekomendasi saat stok cukup", () -> {
            InventoryManager m = newManager();
            m.addBatch(milk(m, "ok", 80, 9));
            addHistory(m, "DAI-T", 10);
            check(m.reorderRecommendations().isEmpty(), "stok 80 > titik pesan 40");
        });

        tests.put("T15 Kerugian kedaluwarsa = qty x harga pokok", () -> {
            InventoryManager m = newManager();
            m.addBatch(milk(m, "dead", 10, -1));
            LossReport r = m.lossReport();
            eq(140000.0, r.expiredLoss(), "10 x 14.000");
            eq(0.0, r.atRiskLoss(), "tidak ada risiko lain");
        });

        tests.put("T16 Kerugian berisiko (proyeksi sell-through) & efek mitigasi diskon", () -> {
            InventoryManager m = newManager();
            m.addBatch(milk(m, "risk", 100, 3));
            addHistory(m, "DAI-T", 10);
            LossReport r = m.lossReport();
            eq(70 * 14000.0, r.atRiskLoss(), "kapasitas 10x3=30 -> 70 berisiko");
            check(r.mitigatedTotal() < r.totalPotentialLoss(), "diskon salvage menurunkan rugi");
            check(r.savings() > 0, "ada penghematan");
        });

        tests.put("T17 Simulasi waktu + pembuangan stok kedaluwarsa tercatat sebagai kerugian riil", () -> {
            InventoryManager m = newManager();
            m.addBatch(milk(m, "sim", 10, 2));
            eq(FreshnessStatus.CRITICAL, m.getInventory().findBatch("sim").getStatus(m.getToday()), "awal kritis");
            m.advanceDays(2);
            eq(FreshnessStatus.EXPIRED, m.getInventory().findBatch("sim").getStatus(m.getToday()), "setelah 2 hari expired");
            eq(140000.0, m.disposeExpired(), "nilai buang 10 x 14.000");
            eq(0, m.getInventory().findBatch("sim").getQuantity(), "stok dikosongkan");
            eq(1, m.getDisposalLog().size(), "tercatat di log");
        });

        tests.put("T18 Hapus batch menghapus data dari inventory & melempar ProductNotFoundException bila tidak ada", () -> {
            InventoryManager m = newManager();
            m.addBatch(milk(m, "del1", 10, 5));
            eq(1, m.getInventory().getAllBatches().size(), "awal 1 batch");
            m.removeBatch("del1");
            eq(0, m.getInventory().getAllBatches().size(), "setelah dihapus 0 batch");
            throwsEx(ProductNotFoundException.class, () -> m.removeBatch("del1"));
        });

        // ---------------- eksekusi ----------------
        int pass = 0;
        List<String> failures = new ArrayList<>();
        System.out.println("HASIL PENGUJIAN SMART FOOD INVENTORY");
        System.out.println("-".repeat(100));
        for (var e : tests.entrySet()) {
            try {
                e.getValue().run();
                pass++;
                System.out.println("[PASS] " + e.getKey());
            } catch (Throwable t) {
                failures.add(e.getKey());
                System.out.println("[FAIL] " + e.getKey() + "  -> " + t.getMessage());
            }
        }
        System.out.println("-".repeat(100));
        System.out.printf("Total: %d skenario | Lulus: %d | Gagal: %d%n", tests.size(), pass, failures.size());
        if (!failures.isEmpty()) System.exit(1);
    }

    /** Membuat batch dengan kode duplikat untuk menguji penolakan di Inventory. */
    private static FoodProduct milkDup(InventoryManager m) throws Exception {
        FoodProduct first = milk(m, "dup", 1, 5);
        m.addBatch(first);
        return milk(m, "dup", 1, 5);
    }
}
