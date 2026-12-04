package smartfood.service;

import smartfood.model.FoodProduct;
import smartfood.model.SalesHistory;

import java.time.LocalDate;

/** Memperkirakan permintaan harian (unit/hari) dari rata-rata penjualan N hari terakhir. */
public class DemandEstimator {
    private final SalesHistory history;
    private final int windowDays;

    public DemandEstimator(SalesHistory history, int windowDays) {
        this.history = history;
        this.windowDays = windowDays;
    }

    /**
     * Jika ada riwayat pada jendela [today-N, today-1] -> total/N.
     * Jika tidak ada riwayat -> fallback minStock/5 (stok minimum dianggap cukup 5 hari).
     */
    public double dailyDemand(FoodProduct p, LocalDate today) {
        LocalDate from = today.minusDays(windowDays);
        LocalDate to = today.minusDays(1);
        if (history.hasRecords(p.getSku(), from, to)) {
            return history.totalQuantity(p.getSku(), from, to) / (double) windowDays;
        }
        return p.getMinStock() / 5.0;
    }
}
