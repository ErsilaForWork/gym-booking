package com.gymbooking.auth.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.gymbooking.common.exception.RequestValidationException;
import tools.jackson.databind.node.ObjectNode;

import java.util.LinkedHashMap;
import java.util.Map;

public final class UpdateProfileRequest {
    private final ObjectNode fields;

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public UpdateProfileRequest(ObjectNode fields) {
        this.fields = fields;
    }

    public ProfileFields validatedProfile() {
        if (fields.isEmpty()) {
            throw new RequestValidationException("body", "must include at least one profile field");
        }
        Map<String, String> submitted = new LinkedHashMap<>();
        Map<String, String> errors = new LinkedHashMap<>();
        fields.properties().forEach(property -> {
            String name = property.getKey();
            var value = property.getValue();
            if (!ProfileFields.EDITABLE_FIELDS.contains(name)) {
                errors.put(name, "is not an editable profile field");
            } else if (value.isNull()) {
                submitted.put(name, null);
            } else if (value.isString()) {
                submitted.put(name, value.stringValue());
            } else {
                errors.put(name, "must be a string");
            }
        });
        return ProfileFields.validate(submitted, errors);
    }
}
