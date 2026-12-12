package ma.ewallet.transfer.domain;

public enum TransferStatus {
    /** Accepted, money not moved yet (or account-service was unreachable: retried later). */
    PENDING,
    COMPLETED,
    /** Rejected by account-service: insufficient funds, frozen or unknown account... */
    FAILED
}
