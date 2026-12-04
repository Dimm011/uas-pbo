package smartfood.model;

/** Satu baris kerugian: batch, jenis kerugian, nilai penuh, dan nilai setelah mitigasi diskon. */
public record LossLine(String batchCode, String productName, int quantity, LossType type,
                       double fullLoss, double mitigatedLoss) {
    public enum LossType { EXPIRED, AT_RISK }
}
