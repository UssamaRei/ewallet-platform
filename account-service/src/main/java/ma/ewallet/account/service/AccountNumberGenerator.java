package ma.ewallet.account.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/** Generates wallet numbers like {@code EW48201937561024}: a prefix and 14 random digits. */
@Component
public class AccountNumberGenerator {

    private static final String PREFIX = "EW";
    private static final int DIGITS = 14;

    private final SecureRandom random = new SecureRandom();

    public String generate() {
        StringBuilder number = new StringBuilder(PREFIX);
        for (int i = 0; i < DIGITS; i++) {
            number.append(random.nextInt(10));
        }
        return number.toString();
    }
}
