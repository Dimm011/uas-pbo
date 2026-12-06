package smartfood.test;

import smartfood.storage.DatabaseConfig;
import smartfood.storage.InMemoryInventoryRepository;
import smartfood.web.JsonUtil;
import smartfood.web.SmartFoodWebServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Automated integration test untuk Web API Java (SmartFoodWebServer).
 * Menjalankan server HTTP nyata pada port acak dan menguji seluruh alur end-to-end.
 */
public class WebApiTest {
    private static int passed = 0;
    private static int failed = 0;
    private static HttpClient client;
    private static String baseUrl;

    public static void main(String[] args) throws Exception {
        SmartFoodWebServer server = new SmartFoodWebServer(
                0, LocalDate.of(2026, 12, 2), new InMemoryInventoryRepository());
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getPort();
        client = HttpClient.newHttpClient();

        System.out.println("HASIL PENGUJIAN WEB API SMART FOOD INVENTORY");
        System.out.println("-".repeat(100));

        try {
            run("W01 GET / menyajikan HTML antarmuka SmartFoodInventory", WebApiTest::w01_servesHtml);
            run("W02 GET /api/state memuat 14 batch DemoData dan summary", WebApiTest::w02_initialState);
            run("W03 POST /api/strategy mengubah strategi diskon runtime", WebApiTest::w03_switchStrategy);
            run("W04 POST /api/sell menjalankan penjualan FEFO lintas batch", WebApiTest::w04_sellFefo);
            run("W05 POST /api/sell-batch pada batch kedaluwarsa mengembalikan 409 ExpiredProductException", WebApiTest::w05_expiredBatchRejected);
            run("W06 POST /api/sell melebihi stok mengembalikan 409 InsufficientStockException", WebApiTest::w06_insufficientStockRejected);
            run("W07 POST /api/products menambah batch baru & validasi input buruk -> 400", WebApiTest::w07_addProductAndValidation);
            run("W08 POST /api/storage-temp mengubah suhu & memangkas umur efektif", WebApiTest::w08_storageTemperaturePenalty);
            run("W09 POST /api/step-day + dispose-expired memajukan waktu & mencatat disposalLog", WebApiTest::w09_stepDayAndDispose);
            run("W10 POST /api/reset mengembalikan data ke kondisi awal", WebApiTest::w10_resetState);
            run("W11 POST /api/products/update mengubah harga & memindahkan unit penyimpanan", WebApiTest::w11_updateProduct);
            run("W12 POST /api/suppliers & /api/storage-units mendaftarkan pemasok & unit baru", WebApiTest::w12_createSupplierAndStorageUnit);
            run("W13 POST /api/sell-cart checkout multi-item secara atomik", WebApiTest::w13_sellCartAtomic);
            run("W14 GET /api/export & salesHistorySummary tersedia", WebApiTest::w14_exportAndSalesHistory);
            run("W15 DatabaseConfig, skema SQL MySQL, dan status storage tersedia", WebApiTest::w15_databaseConfigAndSchema);
            run("W16 POST /api/batch-delete menghapus batch & mengembalikan 404 bila tidak ditemukan", WebApiTest::w16_deleteBatch);
        } finally {
            client.close();
            server.stop();
        }

        System.out.println("-".repeat(100));
        System.out.printf("Total: %d skenario | Lulus: %d | Gagal: %d%n", passed + failed, passed, failed);
        if (failed > 0) System.exit(1);
    }

    private static void w01_servesHtml() throws Exception {
        HttpResponse<String> res = get("/");
        assertTrue(res.statusCode() == 200, "Status harus 200");
        assertTrue(res.body().contains("SmartFoodInventory"), "HTML harus memuat SmartFoodInventory");
        assertTrue(res.body().contains("/api/state"), "HTML harus terhubung ke /api/state");
    }

    @SuppressWarnings("unchecked")
    private static void w02_initialState() throws Exception {
        HttpResponse<String> res = get("/api/state");
        assertTrue(res.statusCode() == 200, "Status harus 200");
        Map<String, Object> state = JsonUtil.parseObject(res.body());
        assertEquals("2026-12-02", state.get("today"), "Tanggal awal harus 2026-12-02");
        List<Object> batches = (List<Object>) state.get("batches");
        assertEquals(14, batches.size(), "DemoData harus memiliki 14 batch");
    }

    @SuppressWarnings("unchecked")
    private static void w03_switchStrategy() throws Exception {
        Map<String, Object> dyn = JsonUtil.parseObject(post("/api/strategy", Map.of("strategy", "DYNAMIC")).body());
        Map<String, Object> agg = JsonUtil.parseObject(post("/api/strategy", Map.of("strategy", "AGGRESSIVE")).body());
        double pDyn = findBatchPrice((List<Object>) dyn.get("batches"), "B-S1");
        double pAgg = findBatchPrice((List<Object>) agg.get("batches"), "B-S1");
        assertTrue(pAgg <= pDyn, "Harga diskon agresif tidak boleh lebih mahal dari dinamis");
        post("/api/strategy", Map.of("strategy", "DYNAMIC"));
    }

    @SuppressWarnings("unchecked")
    private static void w04_sellFefo() throws Exception {
        HttpResponse<String> res = post("/api/sell", Map.of("sku", "DAI-001", "qty", 50));
        assertTrue(res.statusCode() == 200, "Penjualan valid harus 200");
        Map<String, Object> payload = JsonUtil.parseObject(res.body());
        Map<String, Object> receipt = (Map<String, Object>) payload.get("receipt");
        List<Object> lines = (List<Object>) receipt.get("lines");
        assertEquals(2, lines.size(), "Penjualan 50 DAI-001 harus mengambil dari 2 batch (FEFO)");
        Map<String, Object> state = (Map<String, Object>) payload.get("state");
        Map<String, Object> summary = (Map<String, Object>) state.get("summary");
        assertTrue(((Number) summary.get("totalRevenue")).doubleValue() > 0, "Total pendapatan harus bertambah");
    }

    private static void w05_expiredBatchRejected() throws Exception {
        HttpResponse<String> res = post("/api/sell-batch", Map.of("batchCode", "B-Y0", "qty", 1));
        assertEquals(409, res.statusCode(), "Batch kedaluwarsa harus ditolak dengan HTTP 409");
        Map<String, Object> err = JsonUtil.parseObject(res.body());
        assertEquals("ExpiredProductException", err.get("exception"), "Harus melempar ExpiredProductException");
    }

    private static void w06_insufficientStockRejected() throws Exception {
        HttpResponse<String> res = post("/api/sell", Map.of("sku", "BAK-001", "qty", 999));
        assertEquals(409, res.statusCode(), "Stok kurang harus ditolak dengan HTTP 409");
        Map<String, Object> err = JsonUtil.parseObject(res.body());
        assertEquals("InsufficientStockException", err.get("exception"), "Harus melempar InsufficientStockException");
    }

    @SuppressWarnings("unchecked")
    private static void w07_addProductAndValidation() throws Exception {
        HttpResponse<String> bad = post("/api/products", Map.of("name", "", "subclass", "DairyProduct", "stock", 5, "price", 10000));
        assertEquals(400, bad.statusCode(), "Input tidak valid harus HTTP 400");

        HttpResponse<String> ok = post("/api/products", Map.of(
                "name", "Kefir Organik",
                "subclass", "DairyProduct",
                "stock", 15,
                "unitCost", 15000,
                "price", 22000,
                "daysLeft", 6,
                "storageUnitId", "CH-01"
        ));
        assertEquals(200, ok.statusCode(), "Tambah batch valid harus HTTP 200");
        Map<String, Object> state = JsonUtil.parseObject(ok.body());
        List<Object> batches = (List<Object>) state.get("batches");
        assertEquals(15, batches.size(), "Jumlah batch harus bertambah menjadi 15");
    }

    @SuppressWarnings("unchecked")
    private static void w08_storageTemperaturePenalty() throws Exception {
        Map<String, Object> before = JsonUtil.parseObject(get("/api/state").body());
        long daysBefore = findBatchEffectiveDays((List<Object>) before.get("batches"), "B-S2");

        HttpResponse<String> res = post("/api/storage-temp", Map.of("unitId", "CH-01", "temperature", 9.0));
        assertEquals(200, res.statusCode(), "Update suhu harus HTTP 200");
        Map<String, Object> after = JsonUtil.parseObject(res.body());
        long daysAfter = findBatchEffectiveDays((List<Object>) after.get("batches"), "B-S2");
        assertTrue(daysAfter < daysBefore, "Suhu chiller abnormal harus memangkas umur efektif");
    }

    @SuppressWarnings("unchecked")
    private static void w09_stepDayAndDispose() throws Exception {
        HttpResponse<String> step = post("/api/step-day", Map.of("days", 2));
        assertEquals(200, step.statusCode(), "Maju hari harus HTTP 200");
        Map<String, Object> stepState = JsonUtil.parseObject(step.body());
        assertEquals("2026-12-04", stepState.get("today"), "Tanggal harus maju 2 hari");

        HttpResponse<String> disp = post("/api/dispose-expired", Map.of());
        assertEquals(200, disp.statusCode(), "Dispose expired harus HTTP 200");
        Map<String, Object> dispPayload = JsonUtil.parseObject(disp.body());
        assertTrue(((Number) dispPayload.get("disposedValue")).doubleValue() > 0, "Nilai pembuangan harus > 0");
        Map<String, Object> afterState = (Map<String, Object>) dispPayload.get("state");
        List<Object> log = (List<Object>) afterState.get("disposalLog");
        assertTrue(!log.isEmpty(), "disposalLog harus tercatat");
    }

    @SuppressWarnings("unchecked")
    private static void w10_resetState() throws Exception {
        HttpResponse<String> res = post("/api/reset", Map.of());
        assertEquals(200, res.statusCode(), "Reset harus HTTP 200");
        Map<String, Object> state = JsonUtil.parseObject(res.body());
        assertEquals("2026-12-02", state.get("today"), "Tanggal harus kembali ke 2026-12-02");
        List<Object> batches = (List<Object>) state.get("batches");
        assertEquals(14, batches.size(), "Jumlah batch harus kembali ke 14");
    }

    @SuppressWarnings("unchecked")
    private static void w11_updateProduct() throws Exception {
        HttpResponse<String> bad = post("/api/batch-update", Map.of("batchCode", "B-S1", "basePrice", 1000));
        assertEquals(400, bad.statusCode(), "Harga di bawah pokok harus ditolak HTTP 400");

        HttpResponse<String> ok = post("/api/batch-update", Map.of(
                "batchCode", "B-Y1",
                "basePrice", 9000,
                "storageUnitId", "CH-01"
        ));
        assertEquals(200, ok.statusCode(), "Update valid harus HTTP 200");
        Map<String, Object> state = JsonUtil.parseObject(ok.body());
        Map<String, Object> batch = findBatch((List<Object>) state.get("batches"), "B-Y1");
        assertEquals("CH-01", batch.get("storageUnitId"), "Unit penyimpanan B-Y1 harus berpindah ke CH-01");
        assertTrue((Boolean) batch.get("storedProperly"), "Setelah pindah ke CH-01 harus storedProperly=true");
    }

    @SuppressWarnings("unchecked")
    private static void w12_createSupplierAndStorageUnit() throws Exception {
        HttpResponse<String> supRes = post("/api/suppliers", Map.of("name", "PT Segar Abadi", "leadTimeDays", 2));
        assertEquals(200, supRes.statusCode(), "Tambah supplier harus HTTP 200");
        Map<String, Object> supState = JsonUtil.parseObject(supRes.body());
        assertEquals(6, ((List<Object>) supState.get("suppliers")).size(), "Jumlah supplier harus menjadi 6");

        HttpResponse<String> unitRes = post("/api/storage-units", Map.of(
                "id", "CH-03",
                "condition", "CHILLED",
                "temperature", 2.0
        ));
        assertEquals(200, unitRes.statusCode(), "Tambah storage unit harus HTTP 200");
        Map<String, Object> unitState = JsonUtil.parseObject(unitRes.body());
        assertEquals(6, ((List<Object>) unitState.get("storageUnits")).size(), "Jumlah unit penyimpanan harus menjadi 6");
    }

    @SuppressWarnings("unchecked")
    private static void w13_sellCartAtomic() throws Exception {
        post("/api/reset", Map.of());
        // Jika salah satu item melebihi stok, item valid tidak boleh ikut berkurang (atomik)
        HttpResponse<String> fail = post("/api/sell-cart", Map.of("items", List.of(
                Map.of("mode", "SKU", "target", "DAI-001", "qty", 5),
                Map.of("mode", "SKU", "target", "BAK-001", "qty", 999)
        )));
        assertEquals(409, fail.statusCode(), "Cart dengan item stok kurang harus gagal 409");
        Map<String, Object> afterFail = JsonUtil.parseObject(get("/api/state").body());
        Map<String, Object> bS1AfterFail = findBatch((List<Object>) afterFail.get("batches"), "B-S1");
        assertEquals(40, ((Number) bS1AfterFail.get("quantity")).intValue(), "Stok B-S1 harus tetap 40 saat cart gagal");

        HttpResponse<String> ok = post("/api/sell-cart", Map.of("items", List.of(
                Map.of("mode", "SKU", "target", "DAI-001", "qty", 5),
                Map.of("mode", "SKU", "target", "BAK-001", "qty", 3)
        )));
        assertEquals(200, ok.statusCode(), "Cart valid harus HTTP 200");
        Map<String, Object> payload = JsonUtil.parseObject(ok.body());
        assertEquals(2, ((List<Object>) payload.get("receipts")).size(), "Harus menghasilkan 2 struk");
    }

    @SuppressWarnings("unchecked")
    private static void w14_exportAndSalesHistory() throws Exception {
        HttpResponse<String> exp = get("/api/export");
        assertEquals(200, exp.statusCode(), "Export JSON harus HTTP 200");
        Map<String, Object> exported = JsonUtil.parseObject(exp.body());
        List<Object> history = (List<Object>) exported.get("salesHistorySummary");
        assertTrue(history != null && !history.isEmpty(), "salesHistorySummary harus terisi");
    }

    @SuppressWarnings("unchecked")
    private static void w15_databaseConfigAndSchema() throws Exception {
        DatabaseConfig cfg = DatabaseConfig.load();
        assertTrue(cfg.url().contains("jdbc:mysql://"), "URL default harus JDBC MySQL");
        assertEquals("smartfood_inventory", cfg.databaseName(), "Nama database default harus smartfood_inventory");
        Path sqlPath = Files.isRegularFile(Path.of("database", "smartfood_inventory.sql"))
                ? Path.of("database", "smartfood_inventory.sql")
                : Path.of("SmartFoodInventory", "database", "smartfood_inventory.sql");
        assertTrue(Files.isRegularFile(sqlPath), "File database/smartfood_inventory.sql harus ada");
        String sql = Files.readString(sqlPath);
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS food_batches"), "Skema harus mendefinisikan tabel food_batches");

        Map<String, Object> state = JsonUtil.parseObject(get("/api/state").body());
        Map<String, Object> storage = (Map<String, Object>) state.get("storage");
        assertTrue(storage != null && storage.containsKey("mode"), "State harus menyertakan metadata storage");
    }

    @SuppressWarnings("unchecked")
    private static void w16_deleteBatch() throws Exception {
        post("/api/reset", Map.of());
        HttpResponse<String> ok = post("/api/batch-delete", Map.of("batchCode", "B-Y0"));
        assertEquals(200, ok.statusCode(), "Hapus batch yang ada harus HTTP 200");
        Map<String, Object> state = JsonUtil.parseObject(ok.body());
        List<Object> batches = (List<Object>) state.get("batches");
        assertEquals(13, batches.size(), "Jumlah batch setelah dihapus harus 13");

        HttpResponse<String> notFound = post("/api/batch-delete", Map.of("batchCode", "B-Y0"));
        assertEquals(404, notFound.statusCode(), "Hapus batch yang sudah tidak ada harus HTTP 404");
        Map<String, Object> err = JsonUtil.parseObject(notFound.body());
        assertEquals("ProductNotFoundException", err.get("exception"), "Harus melempar ProductNotFoundException");
    }

    // ---------------- Helpers ----------------
    @SuppressWarnings("unchecked")
    private static Map<String, Object> findBatch(List<Object> batches, String code) {
        for (Object o : batches) {
            Map<String, Object> b = (Map<String, Object>) o;
            if (code.equals(b.get("batchCode"))) {
                return b;
            }
        }
        throw new AssertionError("Batch tidak ditemukan: " + code);
    }
    @SuppressWarnings("unchecked")
    private static double findBatchPrice(List<Object> batches, String code) {
        for (Object o : batches) {
            Map<String, Object> b = (Map<String, Object>) o;
            if (code.equals(b.get("batchCode"))) {
                return ((Number) b.get("finalPrice")).doubleValue();
            }
        }
        throw new AssertionError("Batch tidak ditemukan: " + code);
    }

    @SuppressWarnings("unchecked")
    private static long findBatchEffectiveDays(List<Object> batches, String code) {
        for (Object o : batches) {
            Map<String, Object> b = (Map<String, Object>) o;
            if (code.equals(b.get("batchCode"))) {
                return ((Number) b.get("effectiveDaysLeft")).longValue();
            }
        }
        throw new AssertionError("Batch tidak ditemukan: " + code);
    }

    private static HttpResponse<String> get(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + path)).GET().build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(String path, Map<String, Object> body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JsonUtil.stringify(body)))
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    @FunctionalInterface
    private interface TestCase {
        void run() throws Exception;
    }

    private static void run(String name, TestCase tc) {
        try {
            tc.run();
            System.out.println("[PASS] " + name);
            passed++;
        } catch (Throwable t) {
            System.out.println("[FAIL] " + name + " -> " + t.getMessage());
            failed++;
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (!String.valueOf(expected).equals(String.valueOf(actual))) {
            throw new AssertionError(msg + " (diharapkan=" + expected + ", aktual=" + actual + ")");
        }
    }
}
