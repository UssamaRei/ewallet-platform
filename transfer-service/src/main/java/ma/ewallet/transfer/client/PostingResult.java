package ma.ewallet.transfer.client;

/** Final answer from account-service for a transfer. */
public sealed interface PostingResult {

    record Posted(String currency, String targetOwnerId) implements PostingResult {
    }

    record Rejected(String reason) implements PostingResult {
    }
}
