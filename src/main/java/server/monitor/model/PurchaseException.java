package server.monitor.model;

public class PurchaseException extends Exception {
    public enum Reason { OFFLINE, INVENTORY_FULL, INVALID_ITEM, INVALID_GROUP }
    private final Reason reason;

    public PurchaseException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }
    public Reason reason() { return reason; }
}
