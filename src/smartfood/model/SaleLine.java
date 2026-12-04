package smartfood.model;

/** Satu baris penjualan (satu batch). Record = value object immutable. */
public record SaleLine(String batchCode, String productName, int quantity,
                       double basePrice, double finalPrice, double discountRate) {
    public double subtotal() { return quantity * finalPrice; }
    public double discountAmount() { return quantity * (basePrice - finalPrice); }
}
