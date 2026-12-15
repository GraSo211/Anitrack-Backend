package com.graso.anitrack.translation.client;

import lombok.Getter;

/** Error del proveedor de traducción, ya clasificado para que el servicio sepa cuánto esperar. */
@Getter
public class TranslationProviderException extends RuntimeException {

    public enum Reason {
        /** Se terminó la cuota: no sirve reintentar seguido. */
        QUOTA_EXCEEDED,
        /** Clave inválida o sin permiso. */
        INVALID_KEY,
        /** Demasiadas peticiones: alcanza con esperar un poco. */
        RATE_LIMITED,
        OTHER
    }

    private final Reason reason;
    private final int status;

    public TranslationProviderException(Reason reason, int status, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
        this.status = status;
    }

    public TranslationProviderException(Reason reason, int status, String message) {
        this(reason, status, message, null);
    }
}
