package org.unibl.etf.blueStars.exceptions;

import org.unibl.etf.blueStars.models.responses.errors.ApiErrorCode;

public class DomainConflictException extends RuntimeException {
    private final ApiErrorCode code;

    public DomainConflictException(String message) {
        this(ApiErrorCode.RESOURCE_CONFLICT, message);
    }

    public DomainConflictException(ApiErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ApiErrorCode getCode() {
        return code;
    }
}
