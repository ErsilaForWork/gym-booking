package com.gymbooking.auth.dto;

import com.gymbooking.common.exception.RequestValidationException;

import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public record ProfileFields(String firstName, String lastName, String nickName) {
    static final Set<String> EDITABLE_FIELDS = Set.of("firstName", "lastName", "nickName");
    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{M} '\u2019-]+");
    private static final Pattern NICKNAME = Pattern.compile("[A-Za-z_]+");

    static ProfileFields validate(Map<String, String> submitted, Map<String, String> errors) {
        String firstName = stripAndValidate(submitted, errors, "firstName");
        String lastName = stripAndValidate(submitted, errors, "lastName");
        String nickName = stripAndValidate(submitted, errors, "nickName");
        if (!errors.isEmpty()) {
            throw new RequestValidationException(errors);
        }
        return new ProfileFields(firstName, lastName, nickName);
    }

    private static String stripAndValidate(Map<String, String> submitted, Map<String, String> errors, String field) {
        if (!submitted.containsKey(field)) {
            return null;
        }
        String value = submitted.get(field);
        if (value == null) {
            errors.put(field, "must not be null");
            return null;
        }
        value = value.strip();
        if (value.isEmpty() || value.codePointCount(0, value.length()) > 100) {
            errors.put(field, "must contain 1 to 100 Unicode code points");
        } else if (field.equals("nickName")) {
            if (!NICKNAME.matcher(value).matches()) {
                errors.put(field, "must contain only ASCII letters and underscores");
            }
        } else if (!NAME.matcher(value).matches() || value.codePoints().noneMatch(Character::isLetter)) {
            errors.put(field, "must contain a letter and use only letters, combining marks, spaces, hyphens and apostrophes");
        }
        return value;
    }
}
