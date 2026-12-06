package smartfood.service;

import smartfood.model.BatchProjection;
import smartfood.model.FoodProduct;
import smartfood.model.Inventory;
import smartfood.model.LossLine;
import smartfood.model.LossReport;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Menghitung potensi kerugian.
 *  - KEDALUWARSA : qty x harga pokok (tidak ada pemulihan).
 *  - BERISIKO    : qty yang diproyeksikan tidak laku x harga pokok.
 *  - Setelah mitigasi: jika berisiko dijual pada harga salvage, rugi = qty x max(0, pokok - salvage).
 */
public class LossCalculator {
    private final Inventory inventory;
    private final DemandEstimator estimator;
    private final SellThroughProjector projector;
    private final DiscountCalculator discountCalculator;

    public LossCalculator(Inventory inventory, DemandEstimator estimator,
                          SellThroughProjector projector, DiscountCalculator discountCalculator) {
        this.inventory = inventory;
        this.estimator = estimator;
        this.projector = projector;
        this.discountCalculator = discountCalculator;
    }

    public LossReport calculate(LocalDate today) {
        List<LossLine> lines = new ArrayList<>();
        for (String sku : inventory.allSkus()) {
            List<FoodProduct> batches = inventory.batchesBySku(sku);
            double d = estimator.dailyDemand(batches.get(batches.size() - 1), today);
            for (BatchProjection bp : projector.project(batches, d, today)) {
                if (bp.atRisk() == 0) continue;
                FoodProduct b = bp.batch();
                double full = bp.atRisk() * b.getUnitCost();
                if (bp.expired()) {
                    lines.add(new LossLine(b.getBatchCode(), b.getName(), bp.atRisk(),
                            LossLine.LossType.EXPIRED, full, full));
                } else {
                    double perUnit = Math.max(0, b.getUnitCost() - discountCalculator.salvagePrice(b));
                    lines.add(new LossLine(b.getBatchCode(), b.getName(), bp.atRisk(),
                            LossLine.LossType.AT_RISK, full, bp.atRisk() * perUnit));
                }
            }
        }
        return new LossReport(lines);
    }
}
