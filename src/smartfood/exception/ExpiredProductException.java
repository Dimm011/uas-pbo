package smartfood.exception;

import java.time.LocalDate;

/** Dilempar saat ada upaya menjual produk yang sudah kedaluwarsa (termasuk akibat penyimpanan buruk). */
public class ExpiredProductException extends InventoryException {
    public ExpiredProductException(String batchCode, LocalDate expiryDate) {
        super("Batch " + batchCode + " tidak boleh dijual: kedaluwarsa (tanggal " + expiryDate
                + ") atau umur efektifnya habis akibat kondisi penyimpanan.");
    }
}
