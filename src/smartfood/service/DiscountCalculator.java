package smartfood.service;

import smartfood.exception.InvalidDataException;
import smartfood.model.FoodProduct;
import smartfood.strategy.DiscountStrategy;

import java.time.LocalDate;

/**
 * Menghitung harga akhir dari strategi diskon yang aktif.
 * Aturan: harga dibulatkan ke Rp100 terdekat, tidak pernah melebihi harga dasar,
 * dan tidak boleh di bawah floorRatio x harga pokok (batas rugi maksimum).
 */
public class DiscountCalculator {
    private DiscountStrategy strategy;
    private final double floorRatio;

    public DiscountCalculator(DiscountStrategy strategy) {
        this(strategy, 0.6);
    }

    public DiscountCalculator(DiscountStrategy strategy, double floorRatio) {
        if (strategy == null) throw new InvalidDataException("Strategi diskon wajib diisi");
        if (floorRatio <= 0 || floorRatio > 1) throw new InvalidDataException("floorRatio harus di (0,1]");
        this.strategy = strategy;
        this.floorRatio = floorRatio;
    }

    public DiscountStrategy getStrategy() { return strategy; }

    public void setStrategy(DiscountStrategy strategy) {
        if (strategy == null) throw new InvalidDataException("Strategi diskon wajib diisi");
        this.strategy = strategy;
    }

    public double finalPrice(FoodProduct p, LocalDate today) {
        return priceAfter(p, strategy.discountRate(p, today));
    }

    /** Diskon efektif setelah batas harga minimum diterapkan. */
    public double effectiveDiscountRate(FoodProduct p, LocalDate today) {
        return 1.0 - finalPrice(p, today) / p.getBasePrice();
    }

    /** Harga salvage: harga jual terendah yang mungkin (diskon maksimum kategori, tetap di atas floor). */
    public double salvagePrice(FoodProduct p) {
        return priceAfter(p, p.getMaxDiscountRate());
    }

    private double priceAfter(FoodProduct p, double rate) {
        double raw = p.getBasePrice() * (1 - rate);
        double rounded = Math.round(raw / 100.0) * 100.0;
        double floor = p.getUnitCost() * floorRatio;
        return Math.min(p.getBasePrice(), Math.max(rounded, floor));
    }
}
