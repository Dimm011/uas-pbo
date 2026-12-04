package smartfood.exception;

/** Exception dasar (checked) untuk seluruh kesalahan bisnis pada sistem inventori. */
public class InventoryException extends Exception {
    public InventoryException(String message) {
        super(message);
    }
}
