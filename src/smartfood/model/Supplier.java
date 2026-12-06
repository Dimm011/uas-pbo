package smartfood.model;

import smartfood.exception.InvalidDataException;

/** Pemasok produk. Lead time dipakai untuk menghitung titik pemesanan ulang. */
public class Supplier {
    private final String name;
    private final int leadTimeDays;

    public Supplier(String name, int leadTimeDays) {
        if (name == null || name.isBlank()) throw new InvalidDataException("Nama pemasok wajib diisi");
        if (leadTimeDays < 0) throw new InvalidDataException("Lead time tidak boleh negatif");
        this.name = name;
        this.leadTimeDays = leadTimeDays;
    }

    public String getName() { return name; }
    public int getLeadTimeDays() { return leadTimeDays; }

    @Override
    public String toString() { return name + " (lead time " + leadTimeDays + " hari)"; }
}
