package smartfood.exception;

/** Dilempar saat batch, SKU, atau unit penyimpanan yang dicari tidak ada. */
public class ProductNotFoundException extends InventoryException {
    public ProductNotFoundException(String message) {
        super(message);
    }
}
