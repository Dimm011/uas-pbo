package smartfood.model;

import smartfood.exception.InvalidDataException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Menyimpan riwayat penjualan (Collection: ArrayList). */
public class SalesHistory {
    private final List<SaleRecord> records = new ArrayList<>();

    public void addRecord(String sku, LocalDate date, int quantity) {
        if (quantity <= 0) throw new InvalidDataException("Jumlah penjualan harus lebih dari 0");
        records.add(new SaleRecord(sku, date, quantity));
    }

    /** Total terjual untuk SKU pada rentang tanggal [from, to] inklusif. */
    public int totalQuantity(String sku, LocalDate from, LocalDate to) {
        int total = 0;
        for (SaleRecord r : records) {
            if (r.sku().equals(sku) && !r.date().isBefore(from) && !r.date().isAfter(to)) {
                total += r.quantity();
            }
        }
        return total;
    }

    public boolean hasRecords(String sku, LocalDate from, LocalDate to) {
        return records.stream().anyMatch(r -> r.sku().equals(sku)
                && !r.date().isBefore(from) && !r.date().isAfter(to));
    }

    public List<SaleRecord> all() { return Collections.unmodifiableList(records); }
}
