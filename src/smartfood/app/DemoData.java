package smartfood.app;

import smartfood.model.BakeryProduct;
import smartfood.model.DairyProduct;
import smartfood.model.DryGoodsProduct;
import smartfood.model.FrozenProduct;
import smartfood.model.MeatProduct;
import smartfood.model.StorageCondition;
import smartfood.model.StorageUnit;
import smartfood.model.Supplier;
import smartfood.service.InventoryManager;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** Data contoh toko swalayan untuk demo & simulasi. */
public final class DemoData {
    private DemoData() { }

    public static InventoryManager load(LocalDate today) {
        InventoryManager m = new InventoryManager(today);
        var inv = m.getInventory();

        StorageUnit ch1 = inv.createStorageUnit("CH-01", StorageCondition.CHILLED, 3.0);
        StorageUnit ch2 = inv.createStorageUnit("CH-02", StorageCondition.CHILLED, 8.0);   // chiller bermasalah
        StorageUnit fz1 = inv.createStorageUnit("FZ-01", StorageCondition.FROZEN, -20.0);
        StorageUnit fz2 = inv.createStorageUnit("FZ-02", StorageCondition.FROZEN, -8.0);   // freezer bermasalah
        StorageUnit rm1 = inv.createStorageUnit("RM-01", StorageCondition.AMBIENT, 27.0);

        Supplier susu = new Supplier("PT Susu Segar", 2);
        Supplier daging = new Supplier("CV Daging Prima", 1);
        Supplier roti = new Supplier("Toko Roti Sari", 1);
        Supplier beku = new Supplier("Frozen Nusantara", 3);
        Supplier grosir = new Supplier("Grosir Sembako", 4);
        for (Supplier s : new Supplier[]{susu, daging, roti, beku, grosir}) inv.registerSupplier(s);

        m.addBatch(new DairyProduct("B-S1", "DAI-001", "Susu Segar 1L", 40, 14000, 18000, today.plusDays(3), 30, susu, ch1, false));
        m.addBatch(new DairyProduct("B-S2", "DAI-001", "Susu Segar 1L", 60, 14000, 18000, today.plusDays(9), 30, susu, ch1, false));
        m.addBatch(new DairyProduct("B-Y0", "DAI-002", "Yogurt Cup", 12, 5000, 8000, today.minusDays(1), 20, susu, ch2, false));
        m.addBatch(new DairyProduct("B-Y1", "DAI-002", "Yogurt Cup", 50, 5000, 8000, today.plusDays(6), 20, susu, ch2, false));
        m.addBatch(new DairyProduct("B-U1", "DAI-003", "Susu UHT Coklat", 120, 4500, 6500, today.plusDays(120), 50, susu, rm1, true));
        m.addBatch(new MeatProduct("B-A1", "MEA-001", "Dada Ayam Fillet 1kg", 25, 38000, 52000, today.plusDays(2), 15, daging, ch1, true));
        m.addBatch(new MeatProduct("B-M1", "MEA-002", "Sosis Sapi Matang", 30, 22000, 30000, today.plusDays(10), 15, daging, ch1, false));
        m.addBatch(new BakeryProduct("B-R0", "BAK-001", "Roti Tawar", 8, 9000, 14000, today, 20, roti, rm1, false));
        m.addBatch(new BakeryProduct("B-R1", "BAK-001", "Roti Tawar", 35, 9000, 14000, today.plusDays(1), 20, roti, rm1, false));
        m.addBatch(new BakeryProduct("B-R2", "BAK-002", "Roti Kering Kemasan", 60, 7000, 11000, today.plusDays(20), 20, roti, rm1, true));
        m.addBatch(new FrozenProduct("B-N1", "FRZ-001", "Nugget Ayam 500g", 80, 25000, 35000, today.plusDays(90), 40, beku, fz1));
        m.addBatch(new FrozenProduct("B-E1", "FRZ-002", "Es Krim Tub", 40, 30000, 42000, today.plusDays(25), 20, beku, fz2));
        m.addBatch(new DryGoodsProduct("B-D1", "DRY-001", "Mie Instan (dus)", 200, 2800, 3500, today.plusDays(200), 100, grosir, rm1));
        m.addBatch(new DryGoodsProduct("B-D2", "DRY-002", "Biskuit Kaleng", 90, 8000, 11000, today.plusDays(10), 30, grosir, rm1));

        // Riwayat penjualan 14 hari terakhir (rata-rata harian per SKU, dengan variasi kecil)
        Map<String, Integer> avg = new LinkedHashMap<>();
        avg.put("DAI-001", 15); avg.put("DAI-002", 6); avg.put("DAI-003", 12); avg.put("MEA-001", 8);
        avg.put("MEA-002", 5); avg.put("BAK-001", 12); avg.put("BAK-002", 5); avg.put("FRZ-001", 7);
        avg.put("FRZ-002", 3); avg.put("DRY-001", 25); avg.put("DRY-002", 6);
        for (int i = 1; i <= 14; i++) {
            for (var e : avg.entrySet()) {
                int qty = Math.max(1, e.getValue() + (i % 3) - 1);
                inv.getSalesHistory().addRecord(e.getKey(), today.minusDays(i), qty);
            }
        }
        return m;
    }
}
