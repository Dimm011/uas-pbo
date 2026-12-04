package smartfood.exception;

/** Dilempar saat jumlah yang diminta melebihi stok yang layak jual. */
public class InsufficientStockException extends InventoryException {
    private final int requested;
    private final int available;

    public InsufficientStockException(String key, int requested, int available) {
        super("Stok '" + key + "' tidak mencukupi. Diminta: " + requested + ", tersedia (layak jual): " + available);
        this.requested = requested;
        this.available = available;
    }

    public int getRequested() { return requested; }
    public int getAvailable() { return available; }
}
