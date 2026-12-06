package smartfood.app;

import smartfood.exception.InventoryException;
import smartfood.exception.InvalidDataException;
import smartfood.model.BakeryProduct;
import smartfood.model.DairyProduct;
import smartfood.model.DryGoodsProduct;
import smartfood.model.FoodProduct;
import smartfood.model.FrozenProduct;
import smartfood.model.MeatProduct;
import smartfood.model.StorageUnit;
import smartfood.model.Supplier;
import smartfood.service.InventoryManager;
import smartfood.strategy.AggressiveDiscountStrategy;
import smartfood.strategy.DynamicDiscountStrategy;
import smartfood.strategy.NoDiscountStrategy;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Smart Food Expiration & Inventory Management System (console).
 * Jalankan:  java -cp out smartfood.app.Main          (menu interaktif)
 *            java -cp out smartfood.app.Main demo     (simulasi otomatis)
 */
public class Main {
    private static final BufferedReader IN = new BufferedReader(new InputStreamReader(System.in));

    public static void main(String[] args) throws IOException {
        if (args.length > 0 && (args[0].equalsIgnoreCase("desktop") || args[0].equalsIgnoreCase("gui"))) {
            smartfood.ui.SmartFoodDesktopApp.main(new String[0]);
            return;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("web")) {
            smartfood.web.SmartFoodWebApp.main(new String[0]);
            return;
        }
        InventoryManager manager = DemoData.load(LocalDate.of(2026, 12, 2));
        if (args.length > 0 && args[0].equalsIgnoreCase("demo")) {
            runDemo(manager);
            return;
        }
        runMenu(manager);
    }

    // ------------------------------------------------------------------ simulasi otomatis
    private static void runDemo(InventoryManager m) {
        System.out.println("##### SIMULASI SMART FOOD INVENTORY #####");
        ReportPrinter.printDashboard(m);
        ReportPrinter.printStock(m);
        ReportPrinter.printPriority(m);
        ReportPrinter.printPricing(m);
        ReportPrinter.printReorder(m.reorderRecommendations());
        ReportPrinter.printLoss(m.lossReport());

        System.out.println("\n>>> Transaksi: jual 30 Susu Segar (FEFO lintas batch)");
        try {
            ReportPrinter.printReceipt(m.sell("DAI-001", 30));
            System.out.println(">>> Transaksi: jual 500 Roti Tawar (harus gagal)");
            m.sell("BAK-001", 500);
        } catch (InventoryException e) {
            System.out.println("[DITOLAK] " + e.getMessage());
        }
        try {
            System.out.println(">>> Transaksi: jual batch kedaluwarsa B-Y0 (harus gagal)");
            m.sellBatch("B-Y0", 1);
        } catch (InventoryException e) {
            System.out.println("[DITOLAK] " + e.getMessage());
        }

        System.out.println("\n>>> Ganti strategi diskon -> Agresif");
        m.setDiscountStrategy(new AggressiveDiscountStrategy());
        ReportPrinter.printPricing(m);
        m.setDiscountStrategy(new DynamicDiscountStrategy());

        System.out.println("\n>>> Simulasi: 2 hari berlalu");
        m.advanceDays(2);
        ReportPrinter.printDashboard(m);
        ReportPrinter.printLoss(m.lossReport());
        System.out.println("\n>>> Buang stok kedaluwarsa: kerugian riil = "
                + smartfood.util.Money.rp(m.disposeExpired()));
        ReportPrinter.printReorder(m.reorderRecommendations());
    }

    // ------------------------------------------------------------------ menu interaktif
    private static void runMenu(InventoryManager m) throws IOException {
        boolean running = true;
        while (running) {
            System.out.println();
            System.out.println("========== SMART FOOD INVENTORY  [" + m.getToday() + "] ==========");
            System.out.println(" 1. Dashboard & peringatan      7. Ubah suhu unit penyimpanan");
            System.out.println(" 2. Daftar stok                 8. Majukan tanggal simulasi");
            System.out.println(" 3. Prioritas penjualan         9. Buang stok kedaluwarsa");
            System.out.println(" 4. Harga diskon dinamis       10. Ganti strategi diskon");
            System.out.println(" 5. Jual produk (FEFO)         11. Tambah batch baru");
            System.out.println(" 6. Rekomendasi pengadaan      12. Laporan potensi kerugian");
            System.out.println(" 0. Keluar");
            try {
                int choice = readInt("Pilih menu");
                switch (choice) {
                    case 1 -> ReportPrinter.printDashboard(m);
                    case 2 -> ReportPrinter.printStock(m);
                    case 3 -> ReportPrinter.printPriority(m);
                    case 4 -> ReportPrinter.printPricing(m);
                    case 5 -> {
                        String sku = readText("SKU (contoh DAI-001)");
                        int qty = readInt("Jumlah");
                        ReportPrinter.printReceipt(m.sell(sku, qty));
                    }
                    case 6 -> ReportPrinter.printReorder(m.reorderRecommendations());
                    case 7 -> {
                        for (StorageUnit u : m.getInventory().getStorageUnits()) System.out.println("  " + u);
                        String id = readText("ID unit");
                        double t = readDouble("Suhu baru ( C)");
                        m.setStorageTemperature(id, t);
                        System.out.println("Suhu diperbarui.");
                    }
                    case 8 -> {
                        m.advanceDays(readInt("Majukan berapa hari"));
                        System.out.println("Tanggal sistem sekarang: " + m.getToday());
                    }
                    case 9 -> System.out.println("Kerugian riil dari pembuangan: "
                            + smartfood.util.Money.rp(m.disposeExpired()));
                    case 10 -> chooseStrategy(m);
                    case 11 -> addBatch(m);
                    case 12 -> ReportPrinter.printLoss(m.lossReport());
                    case 0 -> running = false;
                    default -> System.out.println("Menu tidak dikenal.");
                }
            } catch (InventoryException e) {
                System.out.println("[GAGAL] " + e.getMessage());
            } catch (InvalidDataException | IllegalArgumentException e) {
                System.out.println("[DATA TIDAK VALID] " + e.getMessage());
            }
        }
        System.out.println("Terima kasih.");
    }

    private static void chooseStrategy(InventoryManager m) throws IOException {
        System.out.println("1. Tanpa diskon  2. Dinamis standar  3. Agresif");
        switch (readInt("Pilih")) {
            case 1 -> m.setDiscountStrategy(new NoDiscountStrategy());
            case 2 -> m.setDiscountStrategy(new DynamicDiscountStrategy());
            case 3 -> m.setDiscountStrategy(new AggressiveDiscountStrategy());
            default -> System.out.println("Pilihan tidak dikenal.");
        }
        System.out.println("Strategi aktif: " + m.getDiscountCalculator().getStrategy().getName());
    }

    private static void addBatch(InventoryManager m) throws IOException, InventoryException {
        System.out.println("Kategori: 1 Dairy, 2 Meat, 3 Bakery, 4 Frozen, 5 DryGoods");
        int cat = readInt("Kategori");
        String code = readText("Kode batch");
        String sku = readText("SKU");
        String name = readText("Nama produk");
        int qty = readInt("Jumlah");
        double cost = readDouble("Harga pokok");
        double price = readDouble("Harga jual dasar");
        int days = readInt("Kedaluwarsa dalam berapa hari dari hari ini");
        int min = readInt("Stok minimum");

        List<Supplier> suppliers = new ArrayList<>(m.getInventory().getSuppliers());
        for (int i = 0; i < suppliers.size(); i++) System.out.println("  " + (i + 1) + ". " + suppliers.get(i));
        Supplier sup = suppliers.get(readInt("Pilih pemasok") - 1);
        String unitId = readText("ID unit penyimpanan (CH-01, FZ-01, RM-01, ...)");
        StorageUnit unit = m.getInventory().getStorageUnit(unitId);
        LocalDate exp = m.getToday().plusDays(days);

        FoodProduct p = switch (cat) {
            case 1 -> new DairyProduct(code, sku, name, qty, cost, price, exp, min, sup, unit, readYesNo("UHT?"));
            case 2 -> new MeatProduct(code, sku, name, qty, cost, price, exp, min, sup, unit, readYesNo("Mentah?"));
            case 3 -> new BakeryProduct(code, sku, name, qty, cost, price, exp, min, sup, unit, readYesNo("Berpengawet?"));
            case 4 -> new FrozenProduct(code, sku, name, qty, cost, price, exp, min, sup, unit);
            case 5 -> new DryGoodsProduct(code, sku, name, qty, cost, price, exp, min, sup, unit);
            default -> throw new InvalidDataException("Kategori tidak dikenal");
        };
        m.addBatch(p);
        System.out.println("Batch ditambahkan: " + p.toReportLine(m.getToday()));
    }

    // ------------------------------------------------------------------ input helper (dengan exception handling)
    private static String readText(String label) throws IOException {
        System.out.print(label + ": ");
        String line = IN.readLine();
        if (line == null) throw new IOException("Input berakhir");
        return line.trim();
    }

    private static int readInt(String label) throws IOException {
        try {
            return Integer.parseInt(readText(label));
        } catch (NumberFormatException e) {
            throw new InvalidDataException("Masukkan angka bulat yang valid");
        }
    }

    private static double readDouble(String label) throws IOException {
        try {
            return Double.parseDouble(readText(label));
        } catch (NumberFormatException e) {
            throw new InvalidDataException("Masukkan angka yang valid");
        }
    }

    private static boolean readYesNo(String label) throws IOException {
        return readText(label + " (y/n)").equalsIgnoreCase("y");
    }
}
