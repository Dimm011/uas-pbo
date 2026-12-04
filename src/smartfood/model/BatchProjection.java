package smartfood.model;

/** Hasil proyeksi sell-through satu batch: berapa yang diperkirakan laku vs berisiko terbuang. */
public record BatchProjection(FoodProduct batch, int expectedSold, int atRisk, boolean expired) { }
