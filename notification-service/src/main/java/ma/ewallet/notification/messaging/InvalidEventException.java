package ma.ewallet.notification.messaging;

/** The event can never be processed: retrying is pointless, it goes to the dead-letter topic. */
public class InvalidEventException extends RuntimeException {

    public InvalidEventException(String message) {
        super(message);
    }
}
