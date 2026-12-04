package smartfood.service;

import smartfood.model.FoodProduct;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Menentukan prioritas penjualan.
 * skor = (100 / (sisaHariEfektif + 1)) x bobotMudahRusak x (1 + min(qty,100)/200)
 * Produk kedaluwarsa / stok 0 bernilai 0 dan tidak masuk antrean jual.
 */
public class PriorityService {

    public double priorityScore(FoodProduct p, LocalDate today) {
        if (!p.isSellable(today)) return 0;
        double eff = Math.max(0, p.effectiveDaysLeft(today));
        double urgency = 100.0 / (eff + 1);
        double volume = 1 + Math.min(p.getQuantity(), 100) / 200.0;
        return Math.round(urgency * p.getPerishabilityWeight() * volume * 100.0) / 100.0;
    }

    public String priorityLevel(double score) {
        if (score >= 40) return "TINGGI";
        if (score >= 15) return "SEDANG";
        return "RENDAH";
    }

    /** Antrean prioritas (PriorityQueue): skor terbesar di depan, seri -> kedaluwarsa lebih awal (FEFO). */
    public PriorityQueue<FoodProduct> buildQueue(Collection<FoodProduct> products, LocalDate today) {
        Comparator<FoodProduct> cmp = Comparator
                .comparingDouble((FoodProduct p) -> priorityScore(p, today)).reversed()
                .thenComparing(FoodProduct::getExpiryDate)
                .thenComparing(FoodProduct::getBatchCode);
        PriorityQueue<FoodProduct> queue = new PriorityQueue<>(cmp);
        for (FoodProduct p : products) {
            if (p.isSellable(today)) queue.add(p);
        }
        return queue;
    }

    public List<FoodProduct> sellingPriorityList(Collection<FoodProduct> products, LocalDate today) {
        PriorityQueue<FoodProduct> queue = buildQueue(products, today);
        List<FoodProduct> ordered = new ArrayList<>();
        while (!queue.isEmpty()) ordered.add(queue.poll());
        return ordered;
    }

    /** Urutan FEFO (First Expired First Out) berdasarkan umur efektif. */
    public Comparator<FoodProduct> fefoComparator(LocalDate today) {
        return Comparator.comparingLong((FoodProduct p) -> p.effectiveDaysLeft(today))
                .thenComparing(FoodProduct::getExpiryDate)
                .thenComparing(FoodProduct::getBatchCode);
    }
}
