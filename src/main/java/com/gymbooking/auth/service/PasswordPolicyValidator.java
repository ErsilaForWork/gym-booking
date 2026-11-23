package com.gymbooking.auth.service;

import com.gymbooking.common.exception.RequestValidationException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class PasswordPolicyValidator {
    private static final String SPECIAL = "!@#$%^&*()-_=+[]{};:,.?/~";
    private static final Pattern NON_LETTERS = Pattern.compile("[^a-z]");
    private static final List<String> SEQUENCES = List.of(
            "abcdefghijklmnopqrstuvwxyz", "01234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm");
    private static final List<String> REVERSED_SEQUENCES = SEQUENCES.stream()
            .map(sequence -> new StringBuilder(sequence).reverse().toString()).toList();
    private static final List<String> WEAK_WORDS = List.of(
            "password", "passwd", "passw0rd", "qwerty", "qwert", "qwertyuiop", "qwery", "admin",
            "administrator", "welcome", "letmein", "iloveyou", "football", "monkey", "dragon",
            "abcabc", "changeme", "default", "secret", "test", "guest", "gymbooking")
            .stream().map(PasswordPolicyValidator::normalizeWeakWord).distinct().toList();

    private PasswordPolicyValidator() {
    }

    public static void validate(String password) {
        validate(password, "password");
    }

    static void validate(String password, String field) {
        String violation = violationReason(password);
        if (violation != null) {
            throw new RequestValidationException(field, violation);
        }
    }

    static String violationReason(String password) {
        if (password == null || password.codePointCount(0, password.length()) < 9) {
            return "must contain at least 9 Unicode code points";
        }
        if (password.length() > 72 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            return "must contain at most 72 UTF-8 bytes";
        }
        if (password.chars().noneMatch(c -> c >= 'a' && c <= 'z')) {
            return "must include a lowercase ASCII letter";
        }
        if (password.chars().noneMatch(c -> c >= 'A' && c <= 'Z')) {
            return "must include an uppercase ASCII letter";
        }
        if (password.chars().noneMatch(c -> c >= '0' && c <= '9')) {
            return "must include a digit";
        }
        if (password.chars().noneMatch(c -> SPECIAL.indexOf(c) >= 0)) {
            return "must include at least one allowed special character";
        }
        if (!password.chars().allMatch(PasswordPolicyValidator::isAllowed)) {
            return "contains a forbidden character; use only ASCII letters, digits and allowed special characters";
        }

        String lowercase = password.toLowerCase(Locale.ROOT);
        if (hasRepeatedBlock(lowercase)) {
            return "must not contain three consecutive copies of a character or a block of 2 to 4 characters";
        }
        if (hasSimpleSequence(lowercase)) {
            return "must not contain a simple sequence of four or more characters";
        }
        String normalized = normalizeWeakWord(lowercase);
        if (WEAK_WORDS.stream().anyMatch(normalized::contains)) {
            return "must not contain a common weak word or a simple disguise of one";
        }
        return null;
    }

    private static boolean isAllowed(int c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                || SPECIAL.indexOf(c) >= 0;
    }

    private static boolean hasRepeatedBlock(String password) {
        for (int size = 1; size <= 4; size++) {
            for (int start = 0; start + 3 * size <= password.length(); start++) {
                if (password.regionMatches(start, password, start + size, size)
                        && password.regionMatches(start, password, start + 2 * size, size)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasSimpleSequence(String password) {
        for (int start = 0; start + 4 <= password.length(); start++) {
            String window = password.substring(start, start + 4);
            if (SEQUENCES.stream().anyMatch(sequence -> sequence.contains(window))
                    || REVERSED_SEQUENCES.stream().anyMatch(sequence -> sequence.contains(window))) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeWeakWord(String value) {
        String replaced = value.toLowerCase(Locale.ROOT)
                .replace('@', 'a').replace('4', 'a').replace('0', 'o').replace('3', 'e')
                .replace('1', 'i').replace('!', 'i').replace('$', 's').replace('5', 's').replace('7', 't');
        return NON_LETTERS.matcher(replaced).replaceAll("");
    }
}
