package com.resumefit.common.error;

/** Also used when a resource exists but belongs to another user, so existence is never leaked. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String resource, Object id) {
        super(resource + " " + id + " not found");
    }
}
