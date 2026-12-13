package com.catalog.common.error;

import java.util.Map;

public record ErrorBody(ErrorPayload error) {

    public record ErrorPayload(String code, String message, Map<String, Object> details) {
    }

    public static ErrorBody of(ErrorCode code, String message, Map<String, Object> details) {
        return new ErrorBody(new ErrorPayload(code.name(), message, details == null ? Map.of() : details));
    }
}
