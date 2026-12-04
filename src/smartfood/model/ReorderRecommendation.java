package smartfood.model;

/** Rekomendasi pengadaan ulang untuk satu SKU. */
public record ReorderRecommendation(String sku, String productName, String supplierName,
                                    int usableStock, double dailyDemand, double reorderPoint,
                                    int recommendedQty, Urgency urgency, String reason) { }
