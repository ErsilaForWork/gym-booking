package com.gymbooking.auth.mapper;

import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserEntity;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {
    public User toModel(UserEntity user) {
        return new User(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(), user.getNickName(),
                user.getRole(), user.isVerified(), user.getCreatedAt(), user.getUpdatedAt());
    }
}
