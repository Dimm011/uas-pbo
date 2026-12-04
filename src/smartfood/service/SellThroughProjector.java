package smartfood.service;

import smartfood.model.BatchProjection;
import smartfood.model.FoodProduct;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Memproyeksikan berapa unit tiap batch yang sempat terjual sebelum kedaluwarsa (FEFO).
 * kapasitas batch k = permintaanHarian x umurEfektif_k - jumlahYangSudahDialokasikanKeBatchSebelumnya
 */
public class SellThroughProjector {

    public List<BatchProjection> project(List<FoodProduct> skuBatches, double dailyDemand, LocalDate today) {
        List<FoodProduct> sorted = new ArrayList<>(skuBatches);
        sorted.sort(Comparator.comparingLong((FoodProduct p) -> p.effectiveDaysLeft(today))
                .thenComparing(FoodProduct::getExpiryDate));

        List<BatchProjection> result = new ArrayList<>();
        double allocated = 0;
        for (FoodProduct b : sorted) {
            if (b.getQuantity() == 0) continue;
            if (!b.isSellable(today)) {
                result.add(new BatchProjection(b, 0, b.getQuantity(), true));
                continue;
            }
            double capacity = Math.max(0, dailyDemand * b.effectiveDaysLeft(today) - allocated);
            int sold = (int) Math.min(b.getQuantity(), Math.floor(capacity));
            allocated += sold;
            result.add(new BatchProjection(b, sold, b.getQuantity() - sold, false));
        }
        return result;
    }
}
