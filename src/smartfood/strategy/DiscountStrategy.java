package smartfood.strategy;

import smartfood.model.FoodProduct;

import java.time.LocalDate;

/** ABSTRACTION + POLYMORPHISM (Strategy Pattern): aturan diskon dapat ditukar saat runtime. */
public interface DiscountStrategy {
    String getName();

    /** Mengembalikan persentase diskon (0.0 .. 0.9) untuk batch pada tanggal tertentu. */
    double discountRate(FoodProduct product, LocalDate today);
}
