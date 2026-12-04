package smartfood.model;

import java.time.LocalDate;

/** Catatan penghapusan (write-off) barang kedaluwarsa. */
public record LossRecord(String batchCode, String productName, int quantity, double value, LocalDate date) { }
