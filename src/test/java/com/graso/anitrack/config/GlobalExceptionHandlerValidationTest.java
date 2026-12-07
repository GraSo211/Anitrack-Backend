package com.graso.anitrack.config;

import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerValidationTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void constraintViolationReturns400() {
        var res = handler.handleConstraintViolation(new ConstraintViolationException("page: must be >= 1", Set.of()));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody()).containsEntry("error", "page: must be >= 1");
    }

    @Test
    void handlerMethodValidationReturns400() {
        HandlerMethodValidationException ex = mock(HandlerMethodValidationException.class);
        when(ex.getMessage()).thenReturn("400 BAD_REQUEST \"Validation failure\"");
        var res = handler.handleHandlerMethodValidation(ex);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody()).containsKey("error");
    }

    @Test
    void webClientErrorKeepsStatusAndBody() {
        var res = handler.handleWebClientResponseException(org.springframework.web.reactive.function.client.WebClientResponseException
                .create(404, "Not Found", org.springframework.http.HttpHeaders.EMPTY, "nope".getBytes(), null));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(res.getBody()).containsEntry("error", "nope");

        var res5 = handler.handleWebClientResponseException(org.springframework.web.reactive.function.client.WebClientResponseException
                .create(502, "Bad Gateway", org.springframework.http.HttpHeaders.EMPTY, "down".getBytes(), null));
        assertThat(res5.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(res5.getBody()).containsEntry("error", "down");
    }
}
