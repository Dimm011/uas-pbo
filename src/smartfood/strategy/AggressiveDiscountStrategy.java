package smartfood.strategy;

import smartfood.model.FoodProduct;

import java.time.LocalDate;

/** INHERITANCE + OVERRIDING: diskon standar x1.25 (maks 80%) untuk cuci gudang. */
public class AggressiveDiscountStrategy extends DynamicDiscountStrategy {
    private static final double MULTIPLIER = 1.25;
    private static final double CAP = 0.80;

    @Override
    public String getName() { return "Diskon Agresif (cuci gudang)"; }

    @Override
    public double discountRate(FoodProduct product, LocalDate today) {
        return Math.min(CAP, super.discountRate(product, today) * MULTIPLIER);
    }
}
