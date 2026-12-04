package smartfood.model;

import java.util.List;

/** Laporan potensi kerugian. */
public record LossReport(List<LossLine> lines) {
    public LossReport {
        lines = List.copyOf(lines);
    }

    public double expiredLoss() { return sum(LossLine.LossType.EXPIRED, false); }
    public double atRiskLoss() { return sum(LossLine.LossType.AT_RISK, false); }
    public double totalPotentialLoss() { return expiredLoss() + atRiskLoss(); }
    public double mitigatedTotal() { return sum(LossLine.LossType.EXPIRED, true) + sum(LossLine.LossType.AT_RISK, true); }
    public double savings() { return totalPotentialLoss() - mitigatedTotal(); }

    private double sum(LossLine.LossType type, boolean mitigated) {
        return lines.stream().filter(l -> l.type() == type)
                .mapToDouble(l -> mitigated ? l.mitigatedLoss() : l.fullLoss()).sum();
    }
}
