package com.gymbooking.auth.service;

import com.gymbooking.common.exception.RequestValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordPolicyValidatorTest {
    private static final String VALID = "R8!mK2$vN";

    @Test
    void validatesLengthInCodePointsAndUtf8Bytes() {
        assertDoesNotThrow(() -> PasswordPolicyValidator.validate(VALID));
        assertDoesNotThrow(() -> PasswordPolicyValidator.validate(VALID.repeat(8)));
        assertReason(null, "at least 9");
        assertReason(VALID.substring(1), "at least 9");
        assertReason("R8!mK2$🧗", "at least 9");
        assertReason(VALID.repeat(8) + "X", "72 UTF-8 bytes");
        assertReason(VALID + "é".repeat(32), "72 UTF-8 bytes");
    }

    @Test
    void requiresLowercaseUppercaseAndDigit() {
        assertReason("R8!MK2$VN", "lowercase ASCII letter");
        assertReason("r8!mk2$vn", "uppercase ASCII letter");
        assertReason("Rx!mKz$vN", "digit");
        assertReason("123456789", "lowercase ASCII letter");
    }

    @Test
    void requiresAPermittedSpecialCharacterAndAcceptsEveryCharacterInTheSet() {
        assertReason("R8KmK2ZvN", "allowed special character");
        "!@#$%^&*()-_=+[]{};:,.?/~".chars().forEach(c ->
                assertDoesNotThrow(() -> PasswordPolicyValidator.validate("R8" + (char) c + "mK2ZvN")));
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "\t", "\n", "é", "Қ", "🧗", "\\", "'", "\"", "|", "`", "<", ">"})
    void rejectsOtherCharactersWithoutTrimming(String extra) {
        assertReason(extra + VALID, "forbidden character");
    }

    @ParameterizedTest
    @ValueSource(strings = {"AaA8!xY2z", "R8!111xYz", "R8!!!xY2z", "AbAbAb9!x", "R8!a1a1a1",
            "R8!abcabcabc", "R8!abcdabcdabcd", "R8!m$#%$#%$#%z", "R8!m%$#~%$#~%$#~z"})
    void rejectsThreeConsecutiveCopiesOfBlocksOfLengthOneToFour(String password) {
        assertReason(password, "three consecutive copies");
    }

    @Test
    void permitsTwoCopiesAndSequencesShorterThanFour() {
        assertDoesNotThrow(() -> PasswordPolicyValidator.validate("R8!mZzYyZzYy"));
        assertDoesNotThrow(() -> PasswordPolicyValidator.validate("R8!mK2$abcvN"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Abcd9!xYz", "R8!mDCBAz", "R8!m1234z", "R8!m4321z", "R8!m7890z", "R8!m0987z",
            "Qwery2026!", "R8!mQWEryZ", "R8!mREWqz", "R8!mASDFz", "R8!mFDSAz", "R8!mZXCVz", "R8!mVCXZz"})
    void rejectsSequenceWindowsInBothDirections(String password) {
        assertReason(password, "simple sequence");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Password1!", "P@ssw0rd9!", "R8!Q-w.e-r_yZ", "Admin2026!", "R8!L37.m3!nZ",
            "R8!Gu3$7Z", "R8!53Cr37z", "R8!d-r-a-g-o-nZ", "R8!gym_bookingZ"})
    void rejectsWeakWordsWithCaseSubstitutionsAndSeparators(String password) {
        assertReason(password, "common weak word");
    }

    @ParameterizedTest
    @ValueSource(strings = {"password", "passwd", "passw0rd", "qwerty", "qwert", "qwertyuiop", "qwery", "admin",
            "administrator", "welcome", "letmein", "iloveyou", "football", "monkey", "dragon", "abcabc",
            "changeme", "default", "secret", "test", "guest", "gymbooking"})
    void rejectsEveryListedWeakWord(String word) {
        assertReason("R8!m" + word.replaceAll("(.)", "$1-") + "Z", "common weak word");
    }

    private static void assertReason(String password, String reason) {
        var failure = assertThrows(RequestValidationException.class, () -> PasswordPolicyValidator.validate(password));
        assertEquals(1, failure.getFields().size());
        String message = failure.getFields().get("password");
        assertTrue(message.contains(reason), () -> "Unexpected validation reason: " + message);
        if (password != null) {
            assertFalse(failure.toString().contains(password));
            assertFalse(message.contains(password));
        }
    }
}
