package ma.ewallet.transfer.service;

import ma.ewallet.transfer.domain.Transfer;

/** @param created false when the request was a retry of an existing transfer (same Idempotency-Key) */
public record TransferResult(Transfer transfer, boolean created) {
}
