package com.graso.anitrack.publiclist;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class PublicDataException extends RuntimeException {
    private final HttpStatus status;

    public PublicDataException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
