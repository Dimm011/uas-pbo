package smartfood.model;

import java.time.LocalDate;
import java.util.List;

/** Struk penjualan hasil FEFO; dapat terdiri dari beberapa batch. */
public record SaleReceipt(String receiptNo, LocalDate date, List<SaleLine> lines) {
    public SaleReceipt {
        lines = List.copyOf(lines);
    }
    public double total() { return lines.stream().mapToDouble(SaleLine::subtotal).sum(); }
    public double totalDiscount() { return lines.stream().mapToDouble(SaleLine::discountAmount).sum(); }
    public int totalQuantity() { return lines.stream().mapToInt(SaleLine::quantity).sum(); }
}
