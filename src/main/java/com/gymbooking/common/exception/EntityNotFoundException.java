package com.gymbooking.common.exception;

public final class EntityNotFoundException extends NotFoundException {
    public EntityNotFoundException(String entity, long id) {
        super("NOT_FOUND", entity + " with ID " + id + " was not found.");
    }
}
