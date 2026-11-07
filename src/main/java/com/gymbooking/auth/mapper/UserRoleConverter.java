package com.gymbooking.auth.mapper;

import com.gymbooking.auth.model.UserRole;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class UserRoleConverter implements AttributeConverter<UserRole, String> {
    @Override
    public String convertToDatabaseColumn(UserRole role) {
        return role == null ? null : role.authority();
    }

    @Override
    public UserRole convertToEntityAttribute(String role) {
        return role == null ? null : UserRole.valueOf(role.substring("ROLE_".length()));
    }
}
