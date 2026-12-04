package smartfood.exception;

/** Unchecked exception untuk data masukan yang melanggar aturan (qty negatif, harga <= 0, dsb). */
public class InvalidDataException extends RuntimeException {
    public InvalidDataException(String message) {
        super(message);
    }
}
