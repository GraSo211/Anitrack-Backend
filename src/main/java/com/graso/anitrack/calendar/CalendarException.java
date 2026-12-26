package com.graso.anitrack.calendar;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class CalendarException extends RuntimeException {
    private final HttpStatus status;

    public CalendarException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
