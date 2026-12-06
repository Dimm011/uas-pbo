package smartfood.service;

import smartfood.model.BatchProjection;
import smartfood.model.FoodProduct;
import smartfood.model.Inventory;
import smartfood.model.ReorderRecommendation;
import smartfood.model.Urgency;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Merekomendasikan pengadaan ulang.
 *  stokTerpakai   = unit yang diperkirakan sempat laku sebelum kedaluwarsa (bukan sekadar stok fisik)
 *  titikPesan     = d x (leadTime + hariCadangan)
 *  hariCakupan    = min(7, max(1, umurRakKhas - leadTime))   -> tidak memesan lebih dari yang sempat terjual
 *  jumlahPesan    = ceil(d x (leadTime + hariCakupan)) - stokTerpakai
 *  Urgensi TINGGI bila stokTerpakai <= d x leadTime (stok habis sebelum barang datang).
 */
public class ReorderAdvisor {
    private final Inventory inventory;
    private final DemandEstimator estimator;
    private final SellThroughProjector projector;
    private final int coverageDays;
    private final int safetyDays;

    public ReorderAdvisor(Inventory inventory, DemandEstimator estimator, SellThroughProjector projector) {
        this(inventory, estimator, projector, 7, 2);
    }

    public ReorderAdvisor(Inventory inventory, DemandEstimator estimator, SellThroughProjector projector,
                          int coverageDays, int safetyDays) {
        this.inventory = inventory;
        this.estimator = estimator;
        this.projector = projector;
        this.coverageDays = coverageDays;
        this.safetyDays = safetyDays;
    }

    public List<ReorderRecommendation> recommend(LocalDate today) {
        List<ReorderRecommendation> result = new ArrayList<>();
        for (String sku : inventory.allSkus()) {
            List<FoodProduct> batches = inventory.batchesBySku(sku);
            FoodProduct ref = batches.get(batches.size() - 1); // batch terbaru sebagai acuan atribut
            double d = estimator.dailyDemand(ref, today);
            if (d <= 0) continue;

            int usable = projector.project(batches, d, today).stream().mapToInt(BatchProjection::expectedSold).sum();
            int lead = ref.getSupplier().getLeadTimeDays();
            double reorderPoint = d * (lead + safetyDays);
            if (usable > reorderPoint) continue;

            int cover = Math.min(coverageDays, Math.max(1, ref.getTypicalShelfLifeDays() - lead));
            int target = (int) Math.ceil(d * (lead + cover));
            int qty = target - usable;
            if (qty <= 0) continue;

            Urgency urgency = usable <= d * lead ? Urgency.HIGH : Urgency.MEDIUM;
            String reason = String.format("stok terpakai %d <= titik pesan %.1f (permintaan %.1f/hari, lead time %d hari)",
                    usable, reorderPoint, d, lead);
            result.add(new ReorderRecommendation(sku, ref.getName(), ref.getSupplier().getName(),
                    usable, d, reorderPoint, qty, urgency, reason));
        }
        result.sort(Comparator.comparing(ReorderRecommendation::urgency)
                .thenComparing(ReorderRecommendation::sku));
        return result;
    }
}
