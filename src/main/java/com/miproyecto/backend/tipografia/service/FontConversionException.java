package com.miproyecto.backend.tipografia.service;

public class FontConversionException extends RuntimeException {
    public FontConversionException(String message) {
        super(message);
    }

    public FontConversionException(String message, Throwable cause) {
        super(message, cause);
    }
}
