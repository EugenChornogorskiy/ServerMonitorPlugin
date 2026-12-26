package server.monitor.model;

public class TaskException extends Exception {
    public enum Reason { OFFLINE, INVALID_ITEM, INVENTORY_FULL,DONT_PLAYED}
    private final Reason reason;

    public TaskException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }
    public Reason reason() { return reason; }
}
