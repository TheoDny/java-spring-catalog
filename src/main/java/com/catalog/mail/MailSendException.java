package com.catalog.mail;

import org.springframework.http.HttpStatus;

import com.catalog.common.error.ApiException;
import com.catalog.common.error.ErrorCode;

public class MailSendException extends ApiException {

    public MailSendException(Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.EMAIL_DELIVERY_FAILED, "Email delivery failed.");
        initCause(cause);
    }
}
