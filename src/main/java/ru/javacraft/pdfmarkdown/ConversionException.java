package ru.javacraft.pdfmarkdown;

import java.io.IOException;

public final class ConversionException extends IOException {
    public enum Reason { INVALID_PDF, PASSWORD_REQUIRED, EXTRACTION_FORBIDDEN, LIMIT_EXCEEDED, OCR_FAILED }
    private final Reason reason;

    /** Создаёт ошибку конвертации с машиночитаемой причиной. */
    public ConversionException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    /** Сохраняет исходное исключение вместе с причиной ошибки конвертации. */
    public ConversionException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    /** Возвращает машиночитаемую причину ошибки конвертации. */
    public Reason reason() { return reason; }
}
