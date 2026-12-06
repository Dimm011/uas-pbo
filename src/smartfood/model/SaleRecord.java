package smartfood.model;

import java.time.LocalDate;

/** Catatan historis penjualan per SKU, dasar estimasi permintaan harian. */
public record SaleRecord(String sku, LocalDate date, int quantity) { }
