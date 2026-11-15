package com.gymbooking.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.util.LinkedHashMap;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
public class RegistrationRequest {
    @NotBlank
    @Email
    @Size(max = 255)
    private String email;

    @JsonDeserialize(using = Text.class)
    private String password;

    @JsonDeserialize(using = Text.class)
    private String firstName;

    @JsonDeserialize(using = Text.class)
    private String lastName;

    @JsonDeserialize(using = Text.class)
    private String nickName;

    @NotNull
    private RegistrationRole role;

    public ProfileFields validatedProfile() {
        Map<String, String> submitted = new LinkedHashMap<>();
        submitted.put("firstName", firstName);
        submitted.put("lastName", lastName);
        submitted.put("nickName", nickName);
        return ProfileFields.validate(submitted, new LinkedHashMap<>());
    }

    static final class Text extends ValueDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "Expected a string.");
            }
            return parser.getString();
        }
    }
}
