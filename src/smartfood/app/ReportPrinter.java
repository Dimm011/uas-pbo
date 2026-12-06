package smartfood.app;

import smartfood.model.FoodProduct;
import smartfood.model.FreshnessStatus;
import smartfood.model.LossLine;
import smartfood.model.LossReport;
import smartfood.model.ReorderRecommendation;
import smartfood.model.SaleLine;
import smartfood.model.SaleReceipt;
import smartfood.model.StorageUnit;
import smartfood.service.InventoryManager;
import smartfood.util.Money;

import java.util.List;
import java.util.Map;

/** Tanggung jawab tunggal: format keluaran ke console. */
public final class ReportPrinter {
    private ReportPrinter() { }

    private static void title(String t) {
        System.out.println();
        System.out.println("=== " + t + " ===");
    }

    public static void printDashboard(InventoryManager m) {
        title("DASHBOARD  |  Tanggal sistem: " + m.getToday());
        System.out.println("Nilai stok (harga pokok): " + Money.rp(m.totalStockValue()));
        Map<FreshnessStatus, Integer> s = m.statusSummary();
        for (var e : s.entrySet()) {
            System.out.printf("  %-24s : %d unit%n", e.getKey().getLabel(), e.getValue());
        }
        System.out.println("Strategi diskon aktif   : " + m.getDiscountCalculator().getStrategy().getName());
        List<String> alerts = m.alerts();
        System.out.println("Peringatan (" + alerts.size() + "):");
        for (String a : alerts) System.out.println("  ! " + a);
    }

    public static void printStock(InventoryManager m) {
        title("DAFTAR STOK PER BATCH");
        for (FoodProduct p : m.getInventory().getAllBatches()) {
            System.out.println(p.toReportLine(m.getToday()));
        }
        System.out.println();
        System.out.println("Unit penyimpanan:");
        for (StorageUnit u : m.getInventory().getStorageUnits()) {
            String flag = u.getType().isWithinRange(u.getCurrentTemperature()) ? "OK" : "ABNORMAL";
            System.out.printf("  %-6s %-10s %6.1f C  %s%n", u.getId(), u.getType().getLabel(), u.getCurrentTemperature(), flag);
        }
    }

    public static void printPriority(InventoryManager m) {
        title("PRIORITAS PENJUALAN (skor tertinggi dijual lebih dulu)");
        System.out.printf("%-3s %-7s %-22s %4s %9s %-7s%n", "No", "Batch", "Produk", "Qty", "Skor", "Level");
        int i = 1;
        for (FoodProduct p : m.sellingPriority()) {
            double score = m.getPriorityService().priorityScore(p, m.getToday());
            System.out.printf("%-3d %-7s %-22s %4d %9.2f %-7s%n", i++, p.getBatchCode(), p.getName(),
                    p.getQuantity(), score, m.getPriorityService().priorityLevel(score));
        }
    }

    public static void printPricing(InventoryManager m) {
        title("HARGA DISKON DINAMIS  [" + m.getDiscountCalculator().getStrategy().getName() + "]");
        System.out.printf("%-7s %-22s %-22s %11s %9s %11s%n", "Batch", "Produk", "Status", "Harga dasar", "Diskon", "Harga kini");
        for (FoodProduct p : m.getInventory().getAllBatches()) {
            if (p.getQuantity() == 0) continue;
            if (p.getStatus(m.getToday()) == FreshnessStatus.EXPIRED) {
                System.out.printf("%-7s %-22s %-22s %11s %9s %11s%n", p.getBatchCode(), p.getName(),
                        p.getStatus(m.getToday()).getLabel(), Money.rp(p.getBasePrice()), "-", "TIDAK DIJUAL");
                continue;
            }
            double price = m.priceNow(p);
            double rate = m.getDiscountCalculator().effectiveDiscountRate(p, m.getToday());
            System.out.printf("%-7s %-22s %-22s %11s %9s %11s%n", p.getBatchCode(), p.getName(),
                    p.getStatus(m.getToday()).getLabel(), Money.rp(p.getBasePrice()), Money.pct(rate), Money.rp(price));
        }
    }

    public static void printReceipt(SaleReceipt r) {
        title("STRUK " + r.receiptNo() + " (" + r.date() + ")");
        for (SaleLine l : r.lines()) {
            System.out.printf("  %-7s %-22s %3d x %11s (diskon %s) = %12s%n", l.batchCode(), l.productName(),
                    l.quantity(), Money.rp(l.finalPrice()), Money.pct(l.discountRate()), Money.rp(l.subtotal()));
        }
        System.out.println("  TOTAL          : " + Money.rp(r.total()));
        System.out.println("  Hemat (diskon) : " + Money.rp(r.totalDiscount()));
    }

    public static void printReorder(List<ReorderRecommendation> list) {
        title("REKOMENDASI PENGADAAN ULANG");
        if (list.isEmpty()) {
            System.out.println("Tidak ada rekomendasi: stok seluruh SKU masih aman.");
            return;
        }
        System.out.printf("%-8s %-22s %-17s %7s %8s %-7s%n", "SKU", "Produk", "Pemasok", "Pesan", "Urgensi", "");
        for (ReorderRecommendation r : list) {
            System.out.printf("%-8s %-22s %-17s %7d %8s%n", r.sku(), r.productName(), r.supplierName(),
                    r.recommendedQty(), r.urgency().getLabel());
            System.out.println("         alasan: " + r.reason());
        }
    }

    public static void printLoss(LossReport report) {
        title("LAPORAN POTENSI KERUGIAN");
        if (report.lines().isEmpty()) {
            System.out.println("Tidak ada potensi kerugian.");
            return;
        }
        System.out.printf("%-7s %-22s %5s %-11s %13s %15s%n", "Batch", "Produk", "Qty", "Jenis", "Rugi penuh", "Rugi (diskon)");
        for (LossLine l : report.lines()) {
            System.out.printf("%-7s %-22s %5d %-11s %13s %15s%n", l.batchCode(), l.productName(), l.quantity(),
                    l.type() == LossLine.LossType.EXPIRED ? "KEDALUWARSA" : "BERISIKO",
                    Money.rp(l.fullLoss()), Money.rp(l.mitigatedLoss()));
        }
        System.out.println("-".repeat(80));
        System.out.println("Kerugian kedaluwarsa              : " + Money.rp(report.expiredLoss()));
        System.out.println("Kerugian berisiko (proyeksi)      : " + Money.rp(report.atRiskLoss()));
        System.out.println("TOTAL POTENSI KERUGIAN            : " + Money.rp(report.totalPotentialLoss()));
        System.out.println("Estimasi rugi jika diskon salvage : " + Money.rp(report.mitigatedTotal()));
        System.out.println("Potensi penghematan               : " + Money.rp(report.savings()));
    }
}
