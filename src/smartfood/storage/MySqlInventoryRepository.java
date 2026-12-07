package smartfood.storage;

import smartfood.app.DemoData;
import smartfood.model.BakeryProduct;
import smartfood.model.DairyProduct;
import smartfood.model.DryGoodsProduct;
import smartfood.model.FoodProduct;
import smartfood.model.FrozenProduct;
import smartfood.model.LossRecord;
import smartfood.model.MeatProduct;
import smartfood.model.SaleLine;
import smartfood.model.SaleReceipt;
import smartfood.model.SaleRecord;
import smartfood.model.StorageCondition;
import smartfood.model.StorageUnit;
import smartfood.model.Supplier;
import smartfood.service.InventoryManager;
import smartfood.strategy.AggressiveDiscountStrategy;
import smartfood.strategy.DiscountStrategy;
import smartfood.strategy.DynamicDiscountStrategy;
import smartfood.strategy.NoDiscountStrategy;

import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Implementasi InventoryRepository berbasis MySQL JDBC (kompatibel dengan XAMPP / phpMyAdmin).
 */
public class MySqlInventoryRepository implements InventoryRepository {
    private final DatabaseConfig config;

    public MySqlInventoryRepository(DatabaseConfig config) throws SQLException, ClassNotFoundException {
        this.config = config;
        loadDriver();
        ensureDatabaseAndTables();
    }

    private static void loadDriver() throws ClassNotFoundException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException primary) {
            Class.forName("com.mysql.jdbc.Driver");
        }
    }

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(config.url(), config.user(), config.password());
    }

    private void ensureDatabaseAndTables() throws SQLException {
        String dbName = config.databaseName();
        if (dbName != null && dbName.matches("[A-Za-z0-9_]+")) {
            try (Connection srvConn = DriverManager.getConnection(config.serverBaseUrl(), config.user(), config.password());
                 Statement st = srvConn.createStatement()) {
                st.executeUpdate("CREATE DATABASE IF NOT EXISTS " + dbName
                        + " CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
            }
        }

        try (Connection conn = openConnection(); Statement st = conn.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS storage_units (
                        id VARCHAR(32) PRIMARY KEY,
                        condition_type ENUM('AMBIENT', 'CHILLED', 'FROZEN') NOT NULL,
                        current_temperature DOUBLE NOT NULL
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS suppliers (
                        name VARCHAR(120) PRIMARY KEY,
                        lead_time_days INT NOT NULL
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS food_batches (
                        batch_code VARCHAR(32) PRIMARY KEY,
                        sku VARCHAR(32) NOT NULL,
                        name VARCHAR(150) NOT NULL,
                        subclass_type ENUM('DairyProduct', 'MeatProduct', 'BakeryProduct', 'FrozenProduct', 'DryGoodsProduct') NOT NULL,
                        special_flag TINYINT(1) NOT NULL DEFAULT 0,
                        quantity INT NOT NULL,
                        unit_cost DOUBLE NOT NULL,
                        base_price DOUBLE NOT NULL,
                        expiry_date DATE NOT NULL,
                        min_stock INT NOT NULL DEFAULT 0,
                        supplier_name VARCHAR(120) NOT NULL,
                        storage_unit_id VARCHAR(32) NOT NULL,
                        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        INDEX idx_food_batches_sku (sku),
                        CONSTRAINT fk_batch_supplier FOREIGN KEY (supplier_name) REFERENCES suppliers(name) ON UPDATE CASCADE,
                        CONSTRAINT fk_batch_storage_unit FOREIGN KEY (storage_unit_id) REFERENCES storage_units(id) ON UPDATE CASCADE
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS sale_receipts (
                        receipt_no VARCHAR(32) PRIMARY KEY,
                        sale_date DATE NOT NULL,
                        total_amount DOUBLE NOT NULL,
                        total_discount DOUBLE NOT NULL,
                        total_quantity INT NOT NULL,
                        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS sale_receipt_lines (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        receipt_no VARCHAR(32) NOT NULL,
                        batch_code VARCHAR(32) NOT NULL,
                        sku VARCHAR(32) NOT NULL,
                        product_name VARCHAR(150) NOT NULL,
                        quantity INT NOT NULL,
                        base_price DOUBLE NOT NULL,
                        final_price DOUBLE NOT NULL,
                        discount_rate DOUBLE NOT NULL,
                        CONSTRAINT fk_line_receipt FOREIGN KEY (receipt_no) REFERENCES sale_receipts(receipt_no) ON DELETE CASCADE,
                        CONSTRAINT fk_line_batch FOREIGN KEY (batch_code) REFERENCES food_batches(batch_code) ON UPDATE CASCADE
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS sales_history (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        sku VARCHAR(32) NOT NULL,
                        sale_date DATE NOT NULL,
                        quantity INT NOT NULL,
                        INDEX idx_sales_history_sku_date (sku, sale_date)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS disposal_logs (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        batch_code VARCHAR(32) NOT NULL,
                        product_name VARCHAR(150) NOT NULL,
                        quantity INT NOT NULL,
                        loss_value DOUBLE NOT NULL,
                        disposal_date DATE NOT NULL,
                        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS app_state (
                        config_key VARCHAR(64) PRIMARY KEY,
                        config_value VARCHAR(255) NOT NULL
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
        }
    }

    @Override
    public boolean isDatabaseConnected() {
        return true;
    }

    @Override
    public String getStorageMode() {
        String db = config.databaseName();
        return "MySQL JDBC (" + (db != null ? db : "smartfood_inventory") + ")";
    }

    @Override
    public String getStatusMessage() {
        return "Terhubung ke database MySQL (" + config.user() + " @ " + config.databaseName() + ").";
    }

    @Override
    public LoadedState loadOrSeed(LocalDate defaultDate) {
        try (Connection conn = openConnection()) {
            if (isTableEmpty(conn, "storage_units") && isTableEmpty(conn, "food_batches")) {
                InventoryManager seeded = DemoData.load(defaultDate);
                seedDatabase(conn, seeded, defaultDate);
                return new LoadedState(seeded, new ArrayList<>(), 1, 1);
            }

            Map<String, String> stateMap = loadAppStateMap(conn);
            LocalDate today = stateMap.containsKey("today")
                    ? LocalDate.parse(stateMap.get("today"))
                    : defaultDate;
            String strategyCode = stateMap.getOrDefault("active_strategy", "DYNAMIC");
            int receiptCounter = Integer.parseInt(stateMap.getOrDefault("receipt_counter", "0"));
            int batchSeq = Integer.parseInt(stateMap.getOrDefault("batch_seq", "1"));
            int restockSeq = Integer.parseInt(stateMap.getOrDefault("restock_seq", "1"));

            InventoryManager manager = new InventoryManager(today);
            manager.setDiscountStrategy(toStrategy(strategyCode));
            manager.getSalesService().setReceiptCounter(receiptCounter);

            Map<String, StorageUnit> units = new LinkedHashMap<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, condition_type, current_temperature FROM storage_units ORDER BY id");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    StorageUnit u = manager.getInventory().createStorageUnit(
                            rs.getString("id"),
                            StorageCondition.valueOf(rs.getString("condition_type")),
                            rs.getDouble("current_temperature"));
                    units.put(u.getId(), u);
                }
            }

            Map<String, Supplier> suppliers = new LinkedHashMap<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT name, lead_time_days FROM suppliers ORDER BY name");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Supplier s = new Supplier(rs.getString("name"), rs.getInt("lead_time_days"));
                    manager.getInventory().registerSupplier(s);
                    suppliers.put(s.getName(), s);
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT batch_code, sku, name, subclass_type, special_flag, quantity, unit_cost, base_price, "
                            + "expiry_date, min_stock, supplier_name, storage_unit_id FROM food_batches ORDER BY created_at, batch_code");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String batchCode = rs.getString("batch_code");
                    String sku = rs.getString("sku");
                    String name = rs.getString("name");
                    String subclass = rs.getString("subclass_type");
                    boolean special = rs.getBoolean("special_flag");
                    int qty = rs.getInt("quantity");
                    double cost = rs.getDouble("unit_cost");
                    double price = rs.getDouble("base_price");
                    LocalDate expiry = rs.getDate("expiry_date").toLocalDate();
                    int minStock = rs.getInt("min_stock");
                    Supplier supplier = suppliers.get(rs.getString("supplier_name"));
                    StorageUnit unit = units.get(rs.getString("storage_unit_id"));
                    manager.addBatch(instantiateProduct(
                            subclass, batchCode, sku, name, qty, cost, price, expiry, minStock, supplier, unit, special));
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT sku, sale_date, quantity FROM sales_history ORDER BY id");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    manager.getInventory().getSalesHistory().addRecord(
                            rs.getString("sku"),
                            rs.getDate("sale_date").toLocalDate(),
                            rs.getInt("quantity"));
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT batch_code, product_name, quantity, loss_value, disposal_date FROM disposal_logs ORDER BY id");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    manager.restoreDisposalRecord(new LossRecord(
                            rs.getString("batch_code"),
                            rs.getString("product_name"),
                            rs.getInt("quantity"),
                            rs.getDouble("loss_value"),
                            rs.getDate("disposal_date").toLocalDate()));
                }
            }

            List<SaleReceipt> receipts = loadReceipts(conn);
            return new LoadedState(manager, receipts, batchSeq, restockSeq);
        } catch (SQLException e) {
            throw new IllegalStateException("Gagal memuat data dari MySQL: " + e.getMessage(), e);
        }
    }

    private List<SaleReceipt> loadReceipts(Connection conn) throws SQLException {
        Map<String, List<SaleLine>> linesByReceipt = new LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT receipt_no, batch_code, product_name, quantity, base_price, final_price, discount_rate "
                        + "FROM sale_receipt_lines ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String receiptNo = rs.getString("receipt_no");
                linesByReceipt.computeIfAbsent(receiptNo, k -> new ArrayList<>())
                        .add(new SaleLine(
                                rs.getString("batch_code"),
                                rs.getString("product_name"),
                                rs.getInt("quantity"),
                                rs.getDouble("base_price"),
                                rs.getDouble("final_price"),
                                rs.getDouble("discount_rate")));
            }
        }

        List<SaleReceipt> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT receipt_no, sale_date FROM sale_receipts ORDER BY created_at DESC, receipt_no DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String no = rs.getString("receipt_no");
                LocalDate date = rs.getDate("sale_date").toLocalDate();
                List<SaleLine> lines = linesByReceipt.getOrDefault(no, List.of());
                result.add(new SaleReceipt(no, date, lines));
            }
        }
        return result;
    }

    @Override
    public void saveAppState(LocalDate today, String activeStrategy, int receiptCounter, int batchSeq, int restockSeq) {
        try (Connection conn = openConnection()) {
            upsertAppState(conn, today, activeStrategy, receiptCounter, batchSeq, restockSeq);
        } catch (SQLException e) {
            throw new IllegalStateException("Gagal menyimpan app_state ke MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public void saveStorageUnit(StorageUnit unit) {
        String sql = "INSERT INTO storage_units (id, condition_type, current_temperature) VALUES (?, ?, ?)";
        try (Connection conn = openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, unit.getId());
            ps.setString(2, unit.getType().name());
            ps.setDouble(3, unit.getCurrentTemperature());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Gagal menyimpan unit penyimpanan ke MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public void updateStorageTemperature(String unitId, double temperature) {
        String sql = "UPDATE storage_units SET current_temperature = ? WHERE id = ?";
        try (Connection conn = openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, temperature);
            ps.setString(2, unitId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Gagal memperbarui suhu unit ke MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public void saveSupplier(Supplier supplier) {
        String sql = "INSERT INTO suppliers (name, lead_time_days) VALUES (?, ?) "
                + "ON DUPLICATE KEY UPDATE lead_time_days = VALUES(lead_time_days)";
        try (Connection conn = openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, supplier.getName());
            ps.setInt(2, supplier.getLeadTimeDays());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Gagal menyimpan pemasok ke MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public void saveBatch(FoodProduct p) {
        String sql = "INSERT INTO food_batches (batch_code, sku, name, subclass_type, special_flag, quantity, "
                + "unit_cost, base_price, expiry_date, min_stock, supplier_name, storage_unit_id) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            bindBatchParams(ps, p);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Gagal menyimpan batch ke MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public void updateBatch(FoodProduct p) {
        String sql = "UPDATE food_batches SET base_price = ?, storage_unit_id = ?, quantity = ? WHERE batch_code = ?";
        try (Connection conn = openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, p.getBasePrice());
            ps.setString(2, p.getStorageUnit().getId());
            ps.setInt(3, p.getQuantity());
            ps.setString(4, p.getBatchCode());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Gagal memperbarui batch di MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public void deleteBatch(String batchCode) {
        String sql = "DELETE FROM food_batches WHERE batch_code = ?";
        try (Connection conn = openConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, batchCode);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Gagal menghapus batch di MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public void saveSale(SaleReceipt receipt, String skuSold, int totalQtySold,
                         List<FoodProduct> updatedBatches, int receiptCounter) {
        try (Connection conn = openConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO sale_receipts (receipt_no, sale_date, total_amount, total_discount, total_quantity) "
                                + "VALUES (?, ?, ?, ?, ?)")) {
                    ps.setString(1, receipt.receiptNo());
                    ps.setDate(2, Date.valueOf(receipt.date()));
                    ps.setDouble(3, receipt.total());
                    ps.setDouble(4, receipt.totalDiscount());
                    ps.setInt(5, receipt.totalQuantity());
                    ps.executeUpdate();
                }

                try (PreparedStatement psLine = conn.prepareStatement(
                        "INSERT INTO sale_receipt_lines (receipt_no, batch_code, sku, product_name, quantity, "
                                + "base_price, final_price, discount_rate) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                    for (SaleLine line : receipt.lines()) {
                        String lineSku = updatedBatches.stream()
                                .filter(b -> b.getBatchCode().equals(line.batchCode()))
                                .map(FoodProduct::getSku)
                                .findFirst()
                                .orElse(skuSold);
                        psLine.setString(1, receipt.receiptNo());
                        psLine.setString(2, line.batchCode());
                        psLine.setString(3, lineSku);
                        psLine.setString(4, line.productName());
                        psLine.setInt(5, line.quantity());
                        psLine.setDouble(6, line.basePrice());
                        psLine.setDouble(7, line.finalPrice());
                        psLine.setDouble(8, line.discountRate());
                        psLine.addBatch();
                    }
                    psLine.executeBatch();
                }

                try (PreparedStatement psHist = conn.prepareStatement(
                        "INSERT INTO sales_history (sku, sale_date, quantity) VALUES (?, ?, ?)")) {
                    psHist.setString(1, skuSold);
                    psHist.setDate(2, Date.valueOf(receipt.date()));
                    psHist.setInt(3, totalQtySold);
                    psHist.executeUpdate();
                }

                try (PreparedStatement psQty = conn.prepareStatement(
                        "UPDATE food_batches SET quantity = ? WHERE batch_code = ?")) {
                    for (FoodProduct b : updatedBatches) {
                        psQty.setInt(1, b.getQuantity());
                        psQty.setString(2, b.getBatchCode());
                        psQty.addBatch();
                    }
                    psQty.executeBatch();
                }

                upsertStateEntry(conn, "receipt_counter", String.valueOf(receiptCounter));
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Gagal menyimpan transaksi penjualan ke MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public void saveDisposal(List<LossRecord> newRecords, List<FoodProduct> disposedBatches) {
        if (newRecords.isEmpty()) return;
        try (Connection conn = openConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement psLog = conn.prepareStatement(
                        "INSERT INTO disposal_logs (batch_code, product_name, quantity, loss_value, disposal_date) "
                                + "VALUES (?, ?, ?, ?, ?)")) {
                    for (LossRecord r : newRecords) {
                        psLog.setString(1, r.batchCode());
                        psLog.setString(2, r.productName());
                        psLog.setInt(3, r.quantity());
                        psLog.setDouble(4, r.value());
                        psLog.setDate(5, Date.valueOf(r.date()));
                        psLog.addBatch();
                    }
                    psLog.executeBatch();
                }

                try (PreparedStatement psBatch = conn.prepareStatement(
                        "UPDATE food_batches SET quantity = 0 WHERE batch_code = ?")) {
                    for (FoodProduct b : disposedBatches) {
                        psBatch.setString(1, b.getBatchCode());
                        psBatch.addBatch();
                    }
                    psBatch.executeBatch();
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Gagal menyimpan log pembuangan ke MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public LoadedState resetToDemo(LocalDate initialDate) {
        InventoryManager fresh = DemoData.load(initialDate);
        try (Connection conn = openConnection()) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("DELETE FROM sale_receipt_lines");
                st.executeUpdate("DELETE FROM sale_receipts");
                st.executeUpdate("DELETE FROM sales_history");
                st.executeUpdate("DELETE FROM disposal_logs");
                st.executeUpdate("DELETE FROM food_batches");
                st.executeUpdate("DELETE FROM suppliers");
                st.executeUpdate("DELETE FROM storage_units");
                st.executeUpdate("DELETE FROM app_state");
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
            conn.commit();
            seedDatabase(conn, fresh, initialDate);
            return new LoadedState(fresh, new ArrayList<>(), 1, 1);
        } catch (SQLException e) {
            throw new IllegalStateException("Gagal mereset database MySQL: " + e.getMessage(), e);
        }
    }

    private void seedDatabase(Connection conn, InventoryManager seeded, LocalDate initialDate) throws SQLException {
        conn.setAutoCommit(false);
        try {
            try (PreparedStatement psUnit = conn.prepareStatement(
                    "INSERT INTO storage_units (id, condition_type, current_temperature) VALUES (?, ?, ?)")) {
                for (StorageUnit u : seeded.getInventory().getStorageUnits()) {
                    psUnit.setString(1, u.getId());
                    psUnit.setString(2, u.getType().name());
                    psUnit.setDouble(3, u.getCurrentTemperature());
                    psUnit.addBatch();
                }
                psUnit.executeBatch();
            }

            try (PreparedStatement psSup = conn.prepareStatement(
                    "INSERT INTO suppliers (name, lead_time_days) VALUES (?, ?)")) {
                for (Supplier s : seeded.getInventory().getSuppliers()) {
                    psSup.setString(1, s.getName());
                    psSup.setInt(2, s.getLeadTimeDays());
                    psSup.addBatch();
                }
                psSup.executeBatch();
            }

            try (PreparedStatement psBatch = conn.prepareStatement(
                    "INSERT INTO food_batches (batch_code, sku, name, subclass_type, special_flag, quantity, "
                            + "unit_cost, base_price, expiry_date, min_stock, supplier_name, storage_unit_id) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                for (FoodProduct p : seeded.getInventory().getAllBatches()) {
                    bindBatchParams(psBatch, p);
                    psBatch.addBatch();
                }
                psBatch.executeBatch();
            }

            try (PreparedStatement psHist = conn.prepareStatement(
                    "INSERT INTO sales_history (sku, sale_date, quantity) VALUES (?, ?, ?)")) {
                for (SaleRecord rec : seeded.getInventory().getSalesHistory().all()) {
                    psHist.setString(1, rec.sku());
                    psHist.setDate(2, Date.valueOf(rec.date()));
                    psHist.setInt(3, rec.quantity());
                    psHist.addBatch();
                }
                psHist.executeBatch();
            }

            upsertAppState(conn, initialDate, "DYNAMIC", 0, 1, 1);
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private static void bindBatchParams(PreparedStatement ps, FoodProduct p) throws SQLException {
        ps.setString(1, p.getBatchCode());
        ps.setString(2, p.getSku());
        ps.setString(3, p.getName());
        ps.setString(4, p.getClass().getSimpleName());
        ps.setBoolean(5, extractSpecialFlag(p));
        ps.setInt(6, p.getQuantity());
        ps.setDouble(7, p.getUnitCost());
        ps.setDouble(8, p.getBasePrice());
        ps.setDate(9, Date.valueOf(p.getExpiryDate()));
        ps.setInt(10, p.getMinStock());
        ps.setString(11, p.getSupplier().getName());
        ps.setString(12, p.getStorageUnit().getId());
    }

    private static boolean extractSpecialFlag(FoodProduct p) {
        if (p instanceof DairyProduct d) return d.isUht();
        if (p instanceof MeatProduct m) return m.isRaw();
        if (p instanceof BakeryProduct b) return b.hasPreservative();
        return false;
    }

    private static FoodProduct instantiateProduct(String subclass, String batchCode, String sku, String name,
                                                    int qty, double cost, double price, LocalDate expiry,
                                                    int minStock, Supplier supplier, StorageUnit unit, boolean special) {
        return switch (subclass) {
            case "DairyProduct" -> new DairyProduct(batchCode, sku, name, qty, cost, price, expiry, minStock, supplier, unit, special);
            case "MeatProduct" -> new MeatProduct(batchCode, sku, name, qty, cost, price, expiry, minStock, supplier, unit, special);
            case "BakeryProduct" -> new BakeryProduct(batchCode, sku, name, qty, cost, price, expiry, minStock, supplier, unit, special);
            case "FrozenProduct" -> new FrozenProduct(batchCode, sku, name, qty, cost, price, expiry, minStock, supplier, unit);
            default -> new DryGoodsProduct(batchCode, sku, name, qty, cost, price, expiry, minStock, supplier, unit);
        };
    }

    private static DiscountStrategy toStrategy(String code) {
        return switch (code) {
            case "AGGRESSIVE" -> new AggressiveDiscountStrategy();
            case "NO_DISCOUNT" -> new NoDiscountStrategy();
            default -> new DynamicDiscountStrategy();
        };
    }

    private static boolean isTableEmpty(Connection conn, String tableName) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + tableName)) {
            return rs.next() && rs.getInt(1) == 0;
        }
    }

    private static Map<String, String> loadAppStateMap(Connection conn) throws SQLException {
        Map<String, String> map = new LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT config_key, config_value FROM app_state");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                map.put(rs.getString("config_key"), rs.getString("config_value"));
            }
        }
        return map;
    }

    private static void upsertAppState(Connection conn, LocalDate today, String activeStrategy,
                                       int receiptCounter, int batchSeq, int restockSeq) throws SQLException {
        upsertStateEntry(conn, "today", today.toString());
        upsertStateEntry(conn, "active_strategy", activeStrategy);
        upsertStateEntry(conn, "receipt_counter", String.valueOf(receiptCounter));
        upsertStateEntry(conn, "batch_seq", String.valueOf(batchSeq));
        upsertStateEntry(conn, "restock_seq", String.valueOf(restockSeq));
    }

    private static void upsertStateEntry(Connection conn, String key, String value) throws SQLException {
        String sql = "INSERT INTO app_state (config_key, config_value) VALUES (?, ?) "
                + "ON DUPLICATE KEY UPDATE config_value = VALUES(config_value)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            ps.setString(2, value);
            ps.executeUpdate();
        }
    }
}
