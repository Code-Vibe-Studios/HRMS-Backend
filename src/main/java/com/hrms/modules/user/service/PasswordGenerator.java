package com.hrms.modules.user.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Set;

@Component
public class PasswordGenerator {

    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final String SPECIAL = "@#$%&*!";
    private static final String ALL = UPPER + LOWER + DIGITS + SPECIAL;

    private final SecureRandom secureRandom = new SecureRandom();

    public String generatePassword() {
        return generatePassword(Set.of());
    }

    public String generatePassword(Set<String> disallowedPasswords) {
        String candidate;
        do {
            candidate = nextPassword();
        } while (disallowedPasswords.contains(candidate));
        return candidate;
    }

    private String nextPassword() {
        int length = 10 + secureRandom.nextInt(3);
        StringBuilder password = new StringBuilder()
                .append(randomChar(UPPER))
                .append(randomChar(LOWER))
                .append(randomChar(DIGITS))
                .append(randomChar(SPECIAL));

        while (password.length() < length) {
            password.append(randomChar(ALL));
        }

        char[] chars = password.toString().toCharArray();
        for (int index = chars.length - 1; index > 0; index--) {
            int swapIndex = secureRandom.nextInt(index + 1);
            char current = chars[index];
            chars[index] = chars[swapIndex];
            chars[swapIndex] = current;
        }
        return new String(chars);
    }

    private char randomChar(String source) {
        return source.charAt(secureRandom.nextInt(source.length()));
    }
}
