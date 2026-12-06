package smartfood.web;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import smartfood.app.DemoData;
import smartfood.exception.ExpiredProductException;
import smartfood.exception.InsufficientStockException;
import smartfood.exception.InvalidDataException;
import smartfood.exception.InventoryException;
import smartfood.exception.ProductNotFoundException;
import smartfood.model.BakeryProduct;
import smartfood.model.DairyProduct;
import smartfood.model.DryGoodsProduct;
import smartfood.model.FoodProduct;
import smartfood.model.FreshnessStatus;
import smartfood.model.FrozenProduct;
import smartfood.model.LossLine;
import smartfood.model.LossRecord;
import smartfood.model.LossReport;
import smartfood.model.MeatProduct;
import smartfood.model.ReorderRecommendation;
import smartfood.model.SaleLine;
import smartfood.model.SaleReceipt;
import smartfood.model.StorageCondition;
import smartfood.model.StorageUnit;
import smartfood.model.Supplier;
import smartfood.service.DemandEstimator;
import smartfood.service.InventoryManager;
import smartfood.storage.InventoryRepository;
import smartfood.storage.InventoryRepositoryFactory;
import smartfood.strategy.AggressiveDiscountStrategy;
import smartfood.strategy.DiscountStrategy;
import smartfood.strategy.DynamicDiscountStrategy;
import smartfood.strategy.NoDiscountStrategy;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Embedded Java HTTP Web Server (pure JDK HttpServer) untuk SmartFoodInventory.
 * Menghubungkan frontend web langsung ke mesin OOD Java (InventoryManager, Service, Strategy, Exception).
 */
public class SmartFoodWebServer {
    private static final DateTimeFormatter ID_DATE =
            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("id-ID"));

    private final LocalDate initialDate;
    private final Object lock = new Object();
    private final List<SaleReceipt> receipts = new ArrayList<>();
    private final HttpServer server;
    private final ExecutorService executor;
    private final InventoryRepository repository;
    private InventoryManager manager;
    private int batchSeq = 1;
    private int restockSeq = 1;

    public SmartFoodWebServer(int port) throws IOException {
        this(port, LocalDate.of(2026, 12, 2));
    }

    public SmartFoodWebServer(int port, LocalDate startDate) throws IOException {
        this(port, startDate, InventoryRepositoryFactory.createDefault());
    }

    public SmartFoodWebServer(int port, LocalDate startDate, InventoryRepository repository) throws IOException {
        this.initialDate = startDate;
        this.repository = repository;
        InventoryRepository.LoadedState loaded = repository.loadOrSeed(startDate);
        this.manager = loaded.manager();
        this.receipts.addAll(loaded.receipts());
        this.batchSeq = loaded.batchSeq();
        this.restockSeq = loaded.restockSeq();
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        this.executor = Executors.newFixedThreadPool(4);
        this.server.setExecutor(this.executor);
        registerRoutes();
    }

    public InventoryRepository getRepository() {
        return repository;
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
        executor.shutdownNow();
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    private void registerRoutes() {
        server.createContext("/", this::handleIndex);
        server.createContext("/api/state", ex -> handleApi(ex, "GET", body -> buildStateMap()));
        server.createContext("/api/step-day", ex -> handleApi(ex, "POST", this::handleStepDay));
        server.createContext("/api/strategy", ex -> handleApi(ex, "POST", this::handleStrategy));
        server.createContext("/api/sell", ex -> handleApi(ex, "POST", this::handleSellBySku));
        server.createContext("/api/sell-batch", ex -> handleApi(ex, "POST", this::handleSellBatch));
        server.createContext("/api/sell-cart", ex -> handleApi(ex, "POST", this::handleSellCart));
        server.createContext("/api/products", ex -> {
            if (!"/api/products".equals(ex.getRequestURI().getPath())) {
                sendJson(ex, 404, Map.of("exception", "NotFound", "message", "Endpoint tidak ditemukan"));
                return;
            }
            handleApi(ex, "POST", this::handleAddProduct);
        });
        server.createContext("/api/products/update", ex -> handleApi(ex, "POST", this::handleUpdateProduct));
        server.createContext("/api/batch-update", ex -> handleApi(ex, "POST", this::handleUpdateProduct));
        server.createContext("/api/batch-delete", ex -> handleApi(ex, "POST", this::handleDeleteBatch));
        server.createContext("/api/restock", ex -> handleApi(ex, "POST", this::handleRestock));
        server.createContext("/api/storage-temp", ex -> handleApi(ex, "POST", this::handleStorageTemp));
        server.createContext("/api/storage-units", ex -> handleApi(ex, "POST", this::handleCreateStorageUnit));
        server.createContext("/api/suppliers", ex -> handleApi(ex, "POST", this::handleCreateSupplier));
        server.createContext("/api/dispose-expired", ex -> handleApi(ex, "POST", this::handleDisposeExpired));
        server.createContext("/api/demo-exception", ex -> handleApi(ex, "POST", this::handleDemoException));
        server.createContext("/api/reset", ex -> handleApi(ex, "POST", this::handleReset));
        server.createContext("/api/export", this::handleExport);
    }

    @FunctionalInterface
    private interface ApiAction {
        Object execute(Map<String, Object> body) throws InventoryException;
    }

    private void handleIndex(HttpExchange ex) throws IOException {
        if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, Map.of("exception", "MethodNotAllowed", "message", "Gunakan metode GET"));
            return;
        }
        String path = ex.getRequestURI().getPath();
        if (!"/".equals(path) && !"/index.html".equals(path)) {
            sendText(ex, 404, "text/plain; charset=utf-8", "404 Not Found");
            return;
        }
        byte[] html = loadIndexHtml();
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", "text/html; charset=utf-8");
        h.set("Cache-Control", "no-store");
        ex.sendResponseHeaders(200, html.length);
        ex.getResponseBody().write(html);
        ex.close();
    }

    private byte[] loadIndexHtml() throws IOException {
        Path[] candidates = {
                Path.of("web", "index.html"),
                Path.of("SmartFoodInventory", "web", "index.html")
        };
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                return Files.readAllBytes(p);
            }
        }
        try (InputStream is = SmartFoodWebServer.class.getResourceAsStream("/web/index.html")) {
            if (is != null) {
                return is.readAllBytes();
            }
        }
        throw new IOException("File web/index.html tidak ditemukan.");
    }

    private void handleApi(HttpExchange ex, String expectedMethod, ApiAction action) throws IOException {
        try {
            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                ex.getResponseHeaders().set("Allow", expectedMethod + ", OPTIONS");
                ex.sendResponseHeaders(204, -1);
                ex.close();
                return;
            }
            if (!expectedMethod.equalsIgnoreCase(ex.getRequestMethod())) {
                sendJson(ex, 405, Map.of("exception", "MethodNotAllowed",
                        "message", "Metode tidak diizinkan. Gunakan " + expectedMethod));
                return;
            }
            String rawBody = readRequestBody(ex);
            Map<String, Object> body = "POST".equalsIgnoreCase(expectedMethod)
                    ? JsonUtil.parseObject(rawBody)
                    : Map.of();

            Object result;
            synchronized (lock) {
                result = action.execute(body);
            }
            sendJson(ex, 200, result);
        } catch (ExpiredProductException | InsufficientStockException e) {
            sendJson(ex, 409, Map.of("exception", e.getClass().getSimpleName(), "message", e.getMessage()));
        } catch (ProductNotFoundException e) {
            sendJson(ex, 404, Map.of("exception", e.getClass().getSimpleName(), "message", e.getMessage()));
        } catch (InvalidDataException | IllegalArgumentException e) {
            sendJson(ex, 400, Map.of("exception", e.getClass().getSimpleName(), "message", e.getMessage()));
        } catch (InventoryException e) {
            sendJson(ex, 400, Map.of("exception", e.getClass().getSimpleName(), "message", e.getMessage()));
        } catch (Exception e) {
            sendJson(ex, 500, Map.of("exception", e.getClass().getSimpleName(),
                    "message", e.getMessage() != null ? e.getMessage() : "Kesalahan internal server"));
        }
    }

    private Object handleStepDay(Map<String, Object> body) {
        int days = JsonUtil.getInt(body, "days", 1);
        manager.advanceDays(days);
        syncAppState();
        return buildStateMap();
    }

    private Object handleStrategy(Map<String, Object> body) {
        String code = JsonUtil.getString(body, "strategy");
        if (code == null || code.isBlank()) {
            throw new InvalidDataException("Kode strategi diskon wajib diisi");
        }
        DiscountStrategy strategy = switch (code.trim().toUpperCase(Locale.ROOT)) {
            case "DYNAMIC" -> new DynamicDiscountStrategy();
            case "AGGRESSIVE" -> new AggressiveDiscountStrategy();
            case "NO_DISCOUNT" -> new NoDiscountStrategy();
            default -> throw new InvalidDataException("Strategi diskon tidak dikenal: " + code);
        };
        manager.setDiscountStrategy(strategy);
        syncAppState();
        return buildStateMap();
    }

    private Object handleSellBySku(Map<String, Object> body) throws InventoryException {
        String sku = JsonUtil.getString(body, "sku");
        int qty = JsonUtil.getInt(body, "qty", 0);
        if (sku == null || sku.isBlank()) {
            throw new InvalidDataException("SKU produk wajib dipilih");
        }
        String cleanSku = sku.trim();
        SaleReceipt receipt = manager.sell(cleanSku, qty);
        receipts.add(0, receipt);
        repository.saveSale(receipt, cleanSku, qty, affectedBatches(receipt),
                manager.getSalesService().getReceiptCounter());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("receipt", receiptToMap(receipt));
        out.put("state", buildStateMap());
        return out;
    }

    private Object handleSellBatch(Map<String, Object> body) throws InventoryException {
        String batchCode = JsonUtil.getString(body, "batchCode");
        int qty = JsonUtil.getInt(body, "qty", 0);
        if (batchCode == null || batchCode.isBlank()) {
            throw new InvalidDataException("Kode batch wajib dipilih");
        }
        String cleanBatch = batchCode.trim();
        FoodProduct target = manager.getInventory().findBatch(cleanBatch);
        SaleReceipt receipt = manager.sellBatch(cleanBatch, qty);
        receipts.add(0, receipt);
        repository.saveSale(receipt, target.getSku(), qty, List.of(target),
                manager.getSalesService().getReceiptCounter());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("receipt", receiptToMap(receipt));
        out.put("state", buildStateMap());
        return out;
    }

    @SuppressWarnings("unchecked")
    private Object handleSellCart(Map<String, Object> body) throws InventoryException {
        Object rawItems = body.get("items");
        if (!(rawItems instanceof List<?> itemList) || itemList.isEmpty()) {
            throw new InvalidDataException("Keranjang belanja masih kosong");
        }

        // Validasi atomik terlebih dahulu agar tidak terjadi pengurangan stok sebagian bila ada item gagal
        LocalDate today = manager.getToday();
        Map<String, Integer> skuRequested = new LinkedHashMap<>();
        Map<String, Integer> batchRequested = new LinkedHashMap<>();

        List<Map<String, Object>> normalized = new ArrayList<>();
        for (Object raw : itemList) {
            if (!(raw instanceof Map<?, ?> m)) {
                throw new InvalidDataException("Format item keranjang tidak valid");
            }
            Map<String, Object> item = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : m.entrySet()) {
                item.put(String.valueOf(e.getKey()), e.getValue());
            }
            String mode = JsonUtil.getString(item, "mode");
            String target = JsonUtil.getString(item, "target");
            int qty = JsonUtil.getInt(item, "qty", 0);
            if (target == null || target.isBlank()) {
                throw new InvalidDataException("Target produk keranjang wajib diisi");
            }
            if (qty <= 0) {
                throw new InvalidDataException("Jumlah item keranjang harus lebih dari 0");
            }
            String cleanTarget = target.trim();
            String cleanMode = mode != null && "BATCH".equalsIgnoreCase(mode.trim()) ? "BATCH" : "SKU";

            if ("BATCH".equals(cleanMode)) {
                FoodProduct b = manager.getInventory().findBatch(cleanTarget);
                if (!b.isSellable(today) && b.getQuantity() > 0) {
                    throw new ExpiredProductException(b.getBatchCode(), b.getExpiryDate());
                }
                int needed = batchRequested.getOrDefault(cleanTarget, 0) + qty;
                if (needed > b.getQuantity()) {
                    throw new InsufficientStockException(cleanTarget, needed, b.getQuantity());
                }
                batchRequested.put(cleanTarget, needed);
            } else {
                List<FoodProduct> batches = manager.getInventory().batchesBySku(cleanTarget);
                if (batches.isEmpty()) {
                    throw new ProductNotFoundException("SKU tidak ditemukan: " + cleanTarget);
                }
                int avail = 0;
                for (FoodProduct b : batches) {
                    if (b.isSellable(today)) avail += b.getQuantity();
                }
                int needed = skuRequested.getOrDefault(cleanTarget, 0) + qty;
                if (needed > avail) {
                    throw new InsufficientStockException(cleanTarget, needed, avail);
                }
                skuRequested.put(cleanTarget, needed);
            }
            normalized.add(Map.of("mode", cleanMode, "target", cleanTarget, "qty", qty));
        }

        List<Map<String, Object>> createdReceipts = new ArrayList<>();
        for (Map<String, Object> item : normalized) {
            String mode = (String) item.get("mode");
            String target = (String) item.get("target");
            int qty = (Integer) item.get("qty");
            if ("BATCH".equals(mode)) {
                FoodProduct b = manager.getInventory().findBatch(target);
                SaleReceipt receipt = manager.sellBatch(target, qty);
                receipts.add(0, receipt);
                repository.saveSale(receipt, b.getSku(), qty, List.of(b),
                        manager.getSalesService().getReceiptCounter());
                createdReceipts.add(receiptToMap(receipt));
            } else {
                SaleReceipt receipt = manager.sell(target, qty);
                receipts.add(0, receipt);
                repository.saveSale(receipt, target, qty, affectedBatches(receipt),
                        manager.getSalesService().getReceiptCounter());
                createdReceipts.add(receiptToMap(receipt));
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("receipts", createdReceipts);
        out.put("state", buildStateMap());
        return out;
    }

    private Object handleAddProduct(Map<String, Object> body) throws ProductNotFoundException {
        String name = JsonUtil.getString(body, "name");
        String subclass = JsonUtil.getString(body, "subclass");
        if (subclass == null || subclass.isBlank()) {
            subclass = JsonUtil.getString(body, "type");
        }
        if (subclass == null || subclass.isBlank()) {
            throw new InvalidDataException("Subclass FoodProduct wajib dipilih");
        }

        int quantity = JsonUtil.getInt(body, "stock", JsonUtil.getInt(body, "quantity", 0));
        if (quantity <= 0) {
            throw new InvalidDataException("Stok awal harus lebih dari 0");
        }
        double basePrice = JsonUtil.getDouble(body, "price", JsonUtil.getDouble(body, "basePrice", 0));
        double defaultCost = Math.max(100, Math.round(basePrice * 0.70 / 100.0) * 100.0);
        double unitCost = JsonUtil.getDouble(body, "unitCost", defaultCost);
        int daysLeft = JsonUtil.getInt(body, "daysLeft", 5);
        int minStock = JsonUtil.getInt(body, "minStock", Math.max(5, quantity / 2));
        boolean specialFlag = JsonUtil.getBoolean(body, "specialFlag", false);

        String batchCode = JsonUtil.getString(body, "batchCode");
        if (batchCode == null || batchCode.isBlank()) {
            batchCode = nextUniqueBatchCode();
        }
        String sku = JsonUtil.getString(body, "sku");
        if (sku == null || sku.isBlank()) {
            sku = suggestSku(subclass);
        }

        Supplier supplier = resolveSupplier(JsonUtil.getString(body, "supplierName"));
        String unitId = JsonUtil.getString(body, "storageUnitId");
        if (unitId == null || unitId.isBlank()) {
            unitId = defaultStorageUnitId(subclass, specialFlag);
        }
        StorageUnit storageUnit = manager.getInventory().getStorageUnit(unitId.trim());
        LocalDate expiryDate = manager.getToday().plusDays(daysLeft);

        FoodProduct product = switch (subclass.trim()) {
            case "DairyProduct" -> new DairyProduct(batchCode.trim(), sku.trim(), name, quantity,
                    unitCost, basePrice, expiryDate, minStock, supplier, storageUnit, specialFlag);
            case "BakeryProduct" -> new BakeryProduct(batchCode.trim(), sku.trim(), name, quantity,
                    unitCost, basePrice, expiryDate, minStock, supplier, storageUnit, specialFlag);
            case "MeatProduct" -> new MeatProduct(batchCode.trim(), sku.trim(), name, quantity,
                    unitCost, basePrice, expiryDate, minStock, supplier, storageUnit, specialFlag);
            case "FrozenProduct" -> new FrozenProduct(batchCode.trim(), sku.trim(), name, quantity,
                    unitCost, basePrice, expiryDate, minStock, supplier, storageUnit);
            case "DryGoodsProduct" -> new DryGoodsProduct(batchCode.trim(), sku.trim(), name, quantity,
                    unitCost, basePrice, expiryDate, minStock, supplier, storageUnit);
            default -> throw new InvalidDataException("Subclass tidak dikenal: " + subclass);
        };
        manager.addBatch(product);
        repository.saveBatch(product);
        syncAppState();
        return buildStateMap();
    }

    private Object handleUpdateProduct(Map<String, Object> body) throws ProductNotFoundException {
        String batchCode = JsonUtil.getString(body, "batchCode");
        if (batchCode == null || batchCode.isBlank()) {
            throw new InvalidDataException("Kode batch wajib diisi");
        }
        FoodProduct product = manager.getInventory().findBatch(batchCode.trim());

        if (body.containsKey("basePrice") && body.get("basePrice") != null) {
            double newPrice = JsonUtil.getDouble(body, "basePrice", product.getBasePrice());
            product.setBasePrice(newPrice);
        }
        String newUnitId = JsonUtil.getString(body, "storageUnitId");
        if (newUnitId != null && !newUnitId.isBlank()) {
            StorageUnit unit = manager.getInventory().getStorageUnit(newUnitId.trim());
            product.setStorageUnit(unit);
        }
        repository.updateBatch(product);
        return buildStateMap();
    }

    private Object handleDeleteBatch(Map<String, Object> body) throws ProductNotFoundException {
        String batchCode = JsonUtil.getString(body, "batchCode");
        if (batchCode == null || batchCode.isBlank()) {
            throw new InvalidDataException("Kode batch wajib diisi");
        }
        String cleanCode = batchCode.trim();
        manager.removeBatch(cleanCode);
        repository.deleteBatch(cleanCode);
        return buildStateMap();
    }

    private Object handleCreateStorageUnit(Map<String, Object> body) {
        String id = JsonUtil.getString(body, "id");
        String condRaw = JsonUtil.getString(body, "condition");
        if (condRaw == null || condRaw.isBlank()) {
            throw new InvalidDataException("Kondisi penyimpanan wajib dipilih (AMBIENT/CHILLED/FROZEN)");
        }
        StorageCondition condition;
        try {
            condition = StorageCondition.valueOf(condRaw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new InvalidDataException("Kondisi penyimpanan tidak dikenal: " + condRaw);
        }
        double temp = body.get("temperature") != null
                ? JsonUtil.getDouble(body, "temperature", condition.defaultTemperature())
                : condition.defaultTemperature();
        StorageUnit created = manager.getInventory().createStorageUnit(
                id == null ? null : id.trim().toUpperCase(Locale.ROOT), condition, temp);
        repository.saveStorageUnit(created);
        return buildStateMap();
    }

    private Object handleCreateSupplier(Map<String, Object> body) {
        String name = JsonUtil.getString(body, "name");
        if (body.get("leadTimeDays") == null) {
            throw new InvalidDataException("Lead time pemasok wajib diisi");
        }
        int leadTime = JsonUtil.getInt(body, "leadTimeDays", 1);
        Supplier supplier = new Supplier(name == null ? null : name.trim(), leadTime);
        manager.getInventory().registerSupplier(supplier);
        repository.saveSupplier(supplier);
        return buildStateMap();
    }

    private void handleExport(HttpExchange ex) throws IOException {
        if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, Map.of("exception", "MethodNotAllowed", "message", "Gunakan metode GET"));
            return;
        }
        byte[] bytes;
        synchronized (lock) {
            bytes = JsonUtil.stringify(buildStateMap()).getBytes(StandardCharsets.UTF_8);
        }
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", "application/json; charset=utf-8");
        h.set("Content-Disposition", "attachment; filename=\"smartfood-report.json\"");
        h.set("Cache-Control", "no-store");
        ex.sendResponseHeaders(200, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }

    private Object handleRestock(Map<String, Object> body) {
        String sku = JsonUtil.getString(body, "sku");
        if (sku == null || sku.isBlank()) {
            throw new InvalidDataException("SKU wajib diisi untuk restock");
        }
        List<FoodProduct> existing = manager.getInventory().batchesBySku(sku.trim());
        if (existing.isEmpty()) {
            throw new InvalidDataException("SKU tidak ditemukan untuk restock: " + sku);
        }
        FoodProduct ref = existing.get(existing.size() - 1);
        int qty = JsonUtil.getInt(body, "qty", 10);
        if (qty <= 0) {
            throw new InvalidDataException("Jumlah restock harus lebih dari 0");
        }
        String code;
        do {
            code = String.format("B-RS%02d", restockSeq++);
        } while (batchExists(code));

        LocalDate exp = manager.getToday().plusDays(ref.getTypicalShelfLifeDays());
        FoodProduct freshBatch = cloneFreshBatch(ref, code, qty, exp);
        manager.addBatch(freshBatch);
        repository.saveBatch(freshBatch);
        syncAppState();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("addedBatchCode", code);
        out.put("state", buildStateMap());
        return out;
    }

    private Object handleStorageTemp(Map<String, Object> body) throws ProductNotFoundException {
        String unitId = JsonUtil.getString(body, "unitId");
        if (unitId == null || unitId.isBlank()) {
            throw new InvalidDataException("ID unit penyimpanan wajib diisi");
        }
        if (body.get("temperature") == null) {
            throw new InvalidDataException("Nilai suhu wajib diisi dengan angka yang valid");
        }
        double temperature = JsonUtil.getDouble(body, "temperature", 0.0);
        String cleanUnitId = unitId.trim();
        manager.setStorageTemperature(cleanUnitId, temperature);
        repository.updateStorageTemperature(cleanUnitId, temperature);
        return buildStateMap();
    }

    private Object handleDisposeExpired(Map<String, Object> body) {
        int prevLogCount = manager.getDisposalLog().size();
        double disposedValue = manager.disposeExpired();
        List<LossRecord> allLogs = manager.getDisposalLog();
        if (allLogs.size() > prevLogCount) {
            List<LossRecord> added = allLogs.subList(prevLogCount, allLogs.size());
            List<FoodProduct> disposedBatches = new ArrayList<>();
            for (LossRecord rec : added) {
                try {
                    disposedBatches.add(manager.getInventory().findBatch(rec.batchCode()));
                } catch (ProductNotFoundException ignored) {
                }
            }
            repository.saveDisposal(added, disposedBatches);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("disposedValue", disposedValue);
        out.put("state", buildStateMap());
        return out;
    }

    private Object handleDemoException(Map<String, Object> body) throws InventoryException {
        LocalDate today = manager.getToday();
        for (FoodProduct p : manager.getInventory().getAllBatches()) {
            if (p.getQuantity() > 0 && p.getStatus(today) == FreshnessStatus.EXPIRED) {
                manager.sellBatch(p.getBatchCode(), 1);
            }
        }
        // Jika belum ada batch kedaluwarsa, picu InsufficientStockException pada batch pertama yang ada stok
        for (FoodProduct p : manager.getInventory().getAllBatches()) {
            if (p.getQuantity() > 0) {
                manager.sellBatch(p.getBatchCode(), p.getQuantity() + 999);
            }
        }
        throw new ProductNotFoundException("Tidak ada batch tersedia untuk simulasi exception.");
    }

    private Object handleReset(Map<String, Object> body) {
        InventoryRepository.LoadedState loaded = repository.resetToDemo(initialDate);
        this.manager = loaded.manager();
        this.receipts.clear();
        this.receipts.addAll(loaded.receipts());
        this.batchSeq = loaded.batchSeq();
        this.restockSeq = loaded.restockSeq();
        return buildStateMap();
    }

    private void syncAppState() {
        repository.saveAppState(
                manager.getToday(),
                strategyCode(manager.getDiscountCalculator().getStrategy()),
                manager.getSalesService().getReceiptCounter(),
                batchSeq,
                restockSeq);
    }

    private List<FoodProduct> affectedBatches(SaleReceipt receipt) {
        List<FoodProduct> list = new ArrayList<>();
        for (SaleLine line : receipt.lines()) {
            try {
                list.add(manager.getInventory().findBatch(line.batchCode()));
            } catch (ProductNotFoundException ignored) {
            }
        }
        return list;
    }

    private Map<String, Object> buildStateMap() {
        LocalDate today = manager.getToday();
        DiscountStrategy strategy = manager.getDiscountCalculator().getStrategy();
        String strategyCode = strategyCode(strategy);

        List<FoodProduct> allBatches = new ArrayList<>(manager.getInventory().getAllBatches());
        List<FoodProduct> priorityOrdered = manager.sellingPriority();
        Map<String, Integer> priorityRank = new LinkedHashMap<>();
        for (int i = 0; i < priorityOrdered.size(); i++) {
            priorityRank.put(priorityOrdered.get(i).getBatchCode(), i + 1);
        }

        int totalStock = 0;
        int nearOrCriticalSkus = 0;
        List<Map<String, Object>> batchList = new ArrayList<>();
        for (FoodProduct p : allBatches) {
            totalStock += p.getQuantity();
            FreshnessStatus status = p.getStatus(today);
            if (p.getQuantity() > 0 && (status == FreshnessStatus.NEAR_EXPIRY || status == FreshnessStatus.CRITICAL)) {
                nearOrCriticalSkus++;
            }
            double finalPrice = manager.priceNow(p);
            double effDiscount = manager.getDiscountCalculator().effectiveDiscountRate(p, today);
            double score = manager.getPriorityService().priorityScore(p, today);
            String level = manager.getPriorityService().priorityLevel(score);

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("batchCode", p.getBatchCode());
            item.put("sku", p.getSku());
            item.put("name", p.getName());
            item.put("category", p.getCategory());
            item.put("subclass", p.getClass().getSimpleName());
            item.put("specialInfo", p.getSpecialInfo());
            item.put("quantity", p.getQuantity());
            item.put("unitCost", p.getUnitCost());
            item.put("basePrice", p.getBasePrice());
            item.put("finalPrice", finalPrice);
            item.put("discountRate", effDiscount);
            item.put("daysToExpiry", p.daysToExpiry(today));
            item.put("storagePenaltyDays", p.storagePenaltyDays());
            item.put("effectiveDaysLeft", p.effectiveDaysLeft(today));
            item.put("expiryDate", p.getExpiryDate().toString());
            item.put("status", status.name());
            item.put("statusLabel", status.getLabel());
            item.put("sellable", p.isSellable(today));
            item.put("storedProperly", p.isStoredProperly());
            item.put("minStock", p.getMinStock());
            item.put("supplierName", p.getSupplier().getName());
            item.put("supplierLeadDays", p.getSupplier().getLeadTimeDays());
            item.put("storageUnitId", p.getStorageUnit().getId());
            item.put("storageCondition", p.getStorageUnit().getType().getLabel());
            item.put("storageTemp", p.getStorageUnit().getCurrentTemperature());
            item.put("priorityScore", score);
            item.put("priorityLevel", level);
            item.put("priorityRank", priorityRank.getOrDefault(p.getBatchCode(), null));
            batchList.add(item);
        }

        List<Map<String, Object>> priorityList = new ArrayList<>();
        for (FoodProduct p : priorityOrdered) {
            double score = manager.getPriorityService().priorityScore(p, today);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("batchCode", p.getBatchCode());
            row.put("sku", p.getSku());
            row.put("name", p.getName());
            row.put("subclass", p.getClass().getSimpleName());
            row.put("quantity", p.getQuantity());
            row.put("effectiveDaysLeft", p.effectiveDaysLeft(today));
            row.put("status", p.getStatus(today).name());
            row.put("priorityScore", score);
            row.put("priorityLevel", manager.getPriorityService().priorityLevel(score));
            priorityList.add(row);
        }

        List<Map<String, Object>> storageList = new ArrayList<>();
        for (StorageUnit u : manager.getInventory().getStorageUnits()) {
            Map<String, Object> su = new LinkedHashMap<>();
            su.put("id", u.getId());
            su.put("condition", u.getType().name());
            su.put("conditionLabel", u.getType().getLabel());
            su.put("currentTemp", u.getCurrentTemperature());
            su.put("minTemp", u.getType().getMinTemp());
            su.put("maxTemp", u.getType().getMaxTemp());
            su.put("withinRange", u.getType().isWithinRange(u.getCurrentTemperature()));
            storageList.add(su);
        }

        List<Map<String, Object>> supplierList = new ArrayList<>();
        for (Supplier s : manager.getInventory().getSuppliers()) {
            Map<String, Object> sp = new LinkedHashMap<>();
            sp.put("name", s.getName());
            sp.put("leadTimeDays", s.getLeadTimeDays());
            supplierList.add(sp);
        }

        List<Map<String, Object>> reorderList = new ArrayList<>();
        for (ReorderRecommendation r : manager.reorderRecommendations()) {
            Map<String, Object> rec = new LinkedHashMap<>();
            rec.put("sku", r.sku());
            rec.put("productName", r.productName());
            rec.put("supplierName", r.supplierName());
            rec.put("usableStock", r.usableStock());
            rec.put("dailyDemand", Math.round(r.dailyDemand() * 10.0) / 10.0);
            rec.put("reorderPoint", Math.round(r.reorderPoint() * 10.0) / 10.0);
            rec.put("recommendedQty", r.recommendedQty());
            rec.put("urgency", r.urgency().name());
            rec.put("urgencyLabel", r.urgency().getLabel());
            rec.put("reason", r.reason());
            reorderList.add(rec);
        }

        LossReport lossReport = manager.lossReport();
        List<Map<String, Object>> lossLines = new ArrayList<>();
        for (LossLine l : lossReport.lines()) {
            Map<String, Object> ll = new LinkedHashMap<>();
            ll.put("batchCode", l.batchCode());
            ll.put("productName", l.productName());
            ll.put("quantity", l.quantity());
            ll.put("type", l.type().name());
            ll.put("fullLoss", l.fullLoss());
            ll.put("mitigatedLoss", l.mitigatedLoss());
            lossLines.add(ll);
        }
        Map<String, Object> lossMap = new LinkedHashMap<>();
        lossMap.put("expiredLoss", lossReport.expiredLoss());
        lossMap.put("atRiskLoss", lossReport.atRiskLoss());
        lossMap.put("totalPotentialLoss", lossReport.totalPotentialLoss());
        lossMap.put("mitigatedTotal", lossReport.mitigatedTotal());
        lossMap.put("savings", lossReport.savings());
        lossMap.put("lines", lossLines);

        List<Map<String, Object>> disposalList = new ArrayList<>();
        for (LossRecord rec : manager.getDisposalLog()) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("batchCode", rec.batchCode());
            d.put("productName", rec.productName());
            d.put("quantity", rec.quantity());
            d.put("value", rec.value());
            d.put("date", rec.date().toString());
            disposalList.add(d);
        }

        double totalRevenue = receipts.stream().mapToDouble(SaleReceipt::total).sum();
        List<Map<String, Object>> receiptList = new ArrayList<>();
        for (SaleReceipt r : receipts) {
            receiptList.add(receiptToMap(r));
        }

        Map<FreshnessStatus, Integer> statusCounts = manager.statusSummary();
        Map<String, Integer> statusSummary = new LinkedHashMap<>();
        for (Map.Entry<FreshnessStatus, Integer> e : statusCounts.entrySet()) {
            statusSummary.put(e.getKey().name(), e.getValue());
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalStock", totalStock);
        summary.put("totalStockValue", manager.totalStockValue());
        summary.put("nearExpiryCount", nearOrCriticalSkus);
        summary.put("totalRevenue", totalRevenue);
        summary.put("statusSummary", statusSummary);
        summary.put("alerts", manager.alerts());

        DemandEstimator estimator = new DemandEstimator(manager.getInventory().getSalesHistory(), 14);
        LocalDate histFrom = today.minusDays(14);
        LocalDate histTo = today.minusDays(1);
        List<Map<String, Object>> salesHistorySummary = new ArrayList<>();
        for (String sku : manager.getInventory().allSkus()) {
            List<FoodProduct> skuBatches = manager.getInventory().batchesBySku(sku);
            if (skuBatches.isEmpty()) continue;
            FoodProduct ref = skuBatches.get(skuBatches.size() - 1);
            int total14 = manager.getInventory().getSalesHistory().totalQuantity(sku, histFrom, histTo);
            double dailyAvg = Math.round(estimator.dailyDemand(ref, today) * 10.0) / 10.0;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("sku", sku);
            row.put("name", ref.getName());
            row.put("total14Days", total14);
            row.put("dailyAvg", dailyAvg);
            salesHistorySummary.add(row);
        }

        Map<String, Object> storageInfo = new LinkedHashMap<>();
        storageInfo.put("connected", repository.isDatabaseConnected());
        storageInfo.put("mode", repository.getStorageMode());
        storageInfo.put("statusMessage", repository.getStatusMessage());

        Map<String, Object> state = new LinkedHashMap<>();
        state.put("storage", storageInfo);
        state.put("today", today.toString());
        state.put("todayFormatted", today.format(ID_DATE));
        state.put("activeStrategy", strategyCode);
        state.put("strategyName", strategy.getName());
        state.put("summary", summary);
        state.put("batches", batchList);
        state.put("priorityList", priorityList);
        state.put("storageUnits", storageList);
        state.put("suppliers", supplierList);
        state.put("reorderRecommendations", reorderList);
        state.put("lossReport", lossMap);
        state.put("disposalLog", disposalList);
        state.put("receipts", receiptList);
        state.put("salesHistorySummary", salesHistorySummary);
        return state;
    }

    private Map<String, Object> receiptToMap(SaleReceipt receipt) {
        List<Map<String, Object>> lines = new ArrayList<>();
        for (SaleLine line : receipt.lines()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("batchCode", line.batchCode());
            row.put("productName", line.productName());
            row.put("quantity", line.quantity());
            row.put("basePrice", line.basePrice());
            row.put("finalPrice", line.finalPrice());
            row.put("discountRate", line.discountRate());
            row.put("subtotal", line.subtotal());
            row.put("discountAmount", line.discountAmount());
            lines.add(row);
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("receiptNo", receipt.receiptNo());
        map.put("date", receipt.date().toString());
        map.put("total", receipt.total());
        map.put("totalDiscount", receipt.totalDiscount());
        map.put("totalQuantity", receipt.totalQuantity());
        map.put("lines", lines);
        return map;
    }

    private String strategyCode(DiscountStrategy strategy) {
        if (strategy instanceof AggressiveDiscountStrategy) return "AGGRESSIVE";
        if (strategy instanceof DynamicDiscountStrategy) return "DYNAMIC";
        return "NO_DISCOUNT";
    }

    private String nextUniqueBatchCode() {
        String code;
        do {
            code = String.format("B-W%02d", batchSeq++);
        } while (batchExists(code));
        return code;
    }

    private boolean batchExists(String code) {
        for (FoodProduct p : manager.getInventory().getAllBatches()) {
            if (p.getBatchCode().equalsIgnoreCase(code)) return true;
        }
        return false;
    }

    private String suggestSku(String subclass) {
        String prefix = switch (subclass.trim()) {
            case "DairyProduct" -> "DAI";
            case "BakeryProduct" -> "BAK";
            case "MeatProduct" -> "MEA";
            case "FrozenProduct" -> "FRZ";
            default -> "DRY";
        };
        int idx = 1;
        while (true) {
            String candidate = String.format("%s-%03d", prefix, idx++);
            if (manager.getInventory().batchesBySku(candidate).isEmpty()) {
                return candidate;
            }
        }
    }

    private Supplier resolveSupplier(String supplierName) {
        if (supplierName != null && !supplierName.isBlank()) {
            for (Supplier s : manager.getInventory().getSuppliers()) {
                if (s.getName().equalsIgnoreCase(supplierName.trim())) {
                    return s;
                }
            }
        }
        return manager.getInventory().getSuppliers().iterator().next();
    }

    private String defaultStorageUnitId(String subclass, boolean specialFlag) {
        StorageCondition target = switch (subclass.trim()) {
            case "DairyProduct" -> specialFlag ? StorageCondition.AMBIENT : StorageCondition.CHILLED;
            case "MeatProduct" -> StorageCondition.CHILLED;
            case "FrozenProduct" -> StorageCondition.FROZEN;
            default -> StorageCondition.AMBIENT;
        };
        for (StorageUnit unit : manager.getInventory().getStorageUnits()) {
            if (unit.getType() == target && unit.getType().isWithinRange(unit.getCurrentTemperature())) {
                return unit.getId();
            }
        }
        for (StorageUnit unit : manager.getInventory().getStorageUnits()) {
            if (unit.getType() == target) return unit.getId();
        }
        return manager.getInventory().getStorageUnits().iterator().next().getId();
    }

    private FoodProduct cloneFreshBatch(FoodProduct ref, String newBatchCode, int qty, LocalDate expiryDate) {
        if (ref instanceof DairyProduct d) {
            return new DairyProduct(newBatchCode, d.getSku(), d.getName(), qty, d.getUnitCost(), d.getBasePrice(),
                    expiryDate, d.getMinStock(), d.getSupplier(), d.getStorageUnit(), d.isUht());
        }
        if (ref instanceof MeatProduct m) {
            return new MeatProduct(newBatchCode, m.getSku(), m.getName(), qty, m.getUnitCost(), m.getBasePrice(),
                    expiryDate, m.getMinStock(), m.getSupplier(), m.getStorageUnit(), m.isRaw());
        }
        if (ref instanceof BakeryProduct b) {
            return new BakeryProduct(newBatchCode, b.getSku(), b.getName(), qty, b.getUnitCost(), b.getBasePrice(),
                    expiryDate, b.getMinStock(), b.getSupplier(), b.getStorageUnit(), b.hasPreservative());
        }
        if (ref instanceof FrozenProduct) {
            return new FrozenProduct(newBatchCode, ref.getSku(), ref.getName(), qty, ref.getUnitCost(), ref.getBasePrice(),
                    expiryDate, ref.getMinStock(), ref.getSupplier(), ref.getStorageUnit());
        }
        return new DryGoodsProduct(newBatchCode, ref.getSku(), ref.getName(), qty, ref.getUnitCost(), ref.getBasePrice(),
                expiryDate, ref.getMinStock(), ref.getSupplier(), ref.getStorageUnit());
    }

    private static String readRequestBody(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void sendJson(HttpExchange ex, int status, Object payload) throws IOException {
        byte[] bytes = JsonUtil.stringify(payload).getBytes(StandardCharsets.UTF_8);
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", "application/json; charset=utf-8");
        h.set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }

    private static void sendText(HttpExchange ex, int status, String contentType, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }
}
