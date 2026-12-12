package ma.ewallet.account.domain;

public class CurrencyMismatchException extends RuntimeException {

    public CurrencyMismatchException(String sourceCurrency, String targetCurrency) {
        super("Cannot transfer from a " + sourceCurrency + " account to a " + targetCurrency + " account");
    }
}
