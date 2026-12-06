package smartfood.storage;

/**
 * Factory yang memilih MySqlInventoryRepository bila konfigurasi aktif & driver/server tersedia,
 * atau jatuh kembali ke InMemoryInventoryRepository secara aman.
 */
public final class InventoryRepositoryFactory {
    private InventoryRepositoryFactory() { }

    public static InventoryRepository createDefault() {
        DatabaseConfig config = DatabaseConfig.load();
        if (!config.enabled()) {
            return new InMemoryInventoryRepository("db.enabled=false (mode In-Memory aktif).");
        }
        try {
            return new MySqlInventoryRepository(config);
        } catch (ClassNotFoundException e) {
            return new InMemoryInventoryRepository(
                    "Driver MySQL JDBC belum ada di folder lib/ (memakai In-Memory fallback).");
        } catch (Exception e) {
            return new InMemoryInventoryRepository(
                    "MySQL tidak terjangkau (" + e.getMessage() + "), memakai In-Memory fallback.");
        }
    }
}
