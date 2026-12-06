package smartfood.model;

import java.time.LocalDate;

/** Kontrak untuk objek yang dapat dicetak sebagai satu baris laporan. */
public interface Reportable {
    String toReportLine(LocalDate today);
}
