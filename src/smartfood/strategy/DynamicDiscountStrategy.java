package smartfood.strategy;

import smartfood.model.FoodProduct;
import smartfood.model.FreshnessStatus;

import java.time.LocalDate;

/**
 * Diskon dinamis standar.
 * rasio  = 1 - sisaHariEfektif / (ambangMendekati + 1)           (0..1, makin dekat expired makin besar)
 * diskon = maksDiskonKategori * (0.3 + 0.7 * rasio)
 * Segar & kedaluwarsa = 0% (kedaluwarsa tidak dijual, bukan didiskon).
 */
public class DynamicDiscountStrategy implements DiscountStrategy {

    @Override
    public String getName() { return "Diskon Dinamis Standar"; }

    @Override
    public double discountRate(FoodProduct product, LocalDate today) {
        FreshnessStatus status = product.getStatus(today);
        if (status == FreshnessStatus.FRESH || status == FreshnessStatus.EXPIRED) return 0;
        double near = product.getNearExpiryThresholdDays();
        double eff = Math.max(0, product.effectiveDaysLeft(today));
        double ratio = Math.min(1.0, Math.max(0.0, 1.0 - eff / (near + 1)));
        return product.getMaxDiscountRate() * (0.3 + 0.7 * ratio);
    }
}
