package smartfood.strategy;

import smartfood.model.FoodProduct;

import java.time.LocalDate;

/** Tanpa diskon (baseline pembanding). */
public class NoDiscountStrategy implements DiscountStrategy {
    @Override public String getName() { return "Tanpa Diskon"; }
    @Override public double discountRate(FoodProduct product, LocalDate today) { return 0; }
}
