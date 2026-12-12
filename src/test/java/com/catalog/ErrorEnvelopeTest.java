package com.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import com.catalog.audit.ApplicationLogService;
import com.catalog.common.error.ApiException;
import com.catalog.common.error.ErrorBody;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.GlobalExceptionHandler;

class ErrorEnvelopeTest {

    @Test
    void apiExceptionUsesRouteErrorEnvelope() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(mock(ApplicationLogService.class));
        var response = handler.handleApi(new ApiException(
                HttpStatus.CONFLICT,
                ErrorCode.EMAIL_TAKEN,
                "Email is already used.",
                java.util.Map.of()));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        ErrorBody body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.error().code()).isEqualTo("EMAIL_TAKEN");
        assertThat(body.error().message()).isEqualTo("Email is already used.");
    }

    @Test
    void unexpectedExceptionIs500Not401() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(mock(ApplicationLogService.class));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/x");
        var response = handler.handleUnexpected(new NullPointerException("boom"), request);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        ErrorBody body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.error().code()).isEqualTo("INTERNAL");
    }
}
