package com.hrms.common.exception;

import org.springframework.http.HttpStatus;

public class TenantRequiredException extends ApiException {

    public TenantRequiredException(String message) {
        super(HttpStatus.UNAUTHORIZED, message);
    }
}
