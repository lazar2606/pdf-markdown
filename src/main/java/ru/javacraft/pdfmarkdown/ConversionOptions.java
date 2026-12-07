package ru.javacraft.pdfmarkdown;

import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import java.util.Objects;

/** Immutable per-conversion limits; coordinates are in PDF points (72 points/inch). */
public record ConversionOptions(String password, boolean removeRepeatedMargins, boolean detectBorderlessTables,
                                int maxPages, long maxInputBytes, int maxAssets,
                                long maxRenderedPixels, long maxOutputBytes, float renderDpi, OcrOptions ocr) {
    /** Нормализует пароль и проверяет лимиты; maxPages=0 отключает ограничение числа страниц. */
    public ConversionOptions {
        password = password == null ? "" : password;
        Objects.requireNonNull(ocr, "OCR options are required");
        if (maxPages < 0 || maxInputBytes < 1 || maxAssets < 1 || maxRenderedPixels < 1
                || maxOutputBytes < 1 || !Float.isFinite(renderDpi) || renderDpi < 72 || renderDpi > 300) {
            throw new IllegalArgumentException("Invalid conversion limits (DPI must be between 72 and 300)");
        }
    }

    /** Сохраняет прежний конструктор, применяя к OCR текущие настройки по умолчанию. */
    public ConversionOptions(String password, boolean margins, boolean tables, int pages, long inputBytes,
                             int assets, long pixels, long outputBytes, float dpi) {
        this(password, margins, tables, pages, inputBytes, assets, pixels, outputBytes, dpi, OcrOptions.defaults());
    }

    /** Возвращает настройки без ограничения страниц, сохраняя остальные ограничения ресурсов. */
    public static ConversionOptions defaults() {
        return new ConversionOptions("", true, true, 0, 100L * 1024 * 1024, 2000,
                25_000_000, 250L * 1024 * 1024, 144);
    }

    /** Создаёт копию настроек с другим паролем PDF. */
    public ConversionOptions withPassword(String value) {
        return new ConversionOptions(value, removeRepeatedMargins, detectBorderlessTables, maxPages,
                maxInputBytes, maxAssets, maxRenderedPixels, maxOutputBytes, renderDpi, ocr);
    }

    /** Создаёт копию общих лимитов с выбранными настройками OCR. */
    public ConversionOptions withOcr(OcrOptions value) {
        return new ConversionOptions(password, removeRepeatedMargins, detectBorderlessTables, maxPages,
                maxInputBytes, maxAssets, maxRenderedPixels, maxOutputBytes, renderDpi, value);
    }

    /** Задаёт положительный лимит страниц либо отключает его значением 0. */
    public ConversionOptions withMaxPages(int value) {
        return new ConversionOptions(password, removeRepeatedMargins, detectBorderlessTables, value,
                maxInputBytes, maxAssets, maxRenderedPixels, maxOutputBytes, renderDpi, ocr);
    }
}
