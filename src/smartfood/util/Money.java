package smartfood.util;

import java.util.Locale;

/** Utilitas format Rupiah dan persen. */
public final class Money {
    private Money() { }

    public static String rp(double value) {
        return String.format(Locale.US, "Rp %,.0f", value).replace(',', '.');
    }

    public static String pct(double rate) {
        return String.format(Locale.US, "%.1f%%", rate * 100);
    }
}
