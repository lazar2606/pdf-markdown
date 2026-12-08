package ru.javacraft.pdfmarkdown.ocr;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;

/** Настройки встроенного OCR; нативные библиотеки и языковые модели поставляются с модулем. */
public record OcrOptions(boolean enabled, String languages, int timeoutSeconds, int dpi,
                         int pageSegMode, boolean denoise, boolean bookLayout, boolean automatic,
                         @JsonIgnore Path tessdataDirectory) {
    private static final Set<Integer> PAGE_MODES = Set.of(3, 4, 6, 11);

    /** Проверяет коды языков и диапазоны OCR, не загружая модели. */
    public OcrOptions {
        validateLanguages(languages, tessdataDirectory != null);
        if (tessdataDirectory != null) tessdataDirectory = tessdataDirectory.toAbsolutePath().normalize();
        if (!PAGE_MODES.contains(pageSegMode)) throw new IllegalArgumentException("OCR PSM must be 3, 4, 6 or 11");
        if (bookLayout && pageSegMode != 3) throw new IllegalArgumentException("Book layout requires OCR PSM 3");
        if (timeoutSeconds < 1 || timeoutSeconds > 600 || dpi < 72 || dpi > 300) {
            throw new IllegalArgumentException("OCR timeout must be 1..600 seconds; DPI must be 72..300");
        }
    }

    /** Сохраняет прежний конструктор для встроенных моделей. */
    public OcrOptions(boolean enabled, String languages, int timeoutSeconds, int dpi,
                      int pageSegMode, boolean denoise, boolean bookLayout, boolean automatic) {
        this(enabled, languages, timeoutSeconds, dpi, pageSegMode, denoise, bookLayout, automatic, null);
    }

    /** Сохраняет прежний конструктор с автоматической разметкой и без фильтрации изображения. */
    public OcrOptions(boolean enabled, String languages, int timeoutSeconds, int dpi) {
        this(enabled, languages, timeoutSeconds, dpi, 3, false);
    }

    /** Сохраняет настройки обычных документов без книжного анализа разметки. */
    public OcrOptions(boolean enabled, String languages, int timeoutSeconds, int dpi, int pageSegMode, boolean denoise) {
        this(enabled, languages, timeoutSeconds, dpi, pageSegMode, denoise, false);
    }

    /** Сохраняет явные настройки прежнего API без автоматической замены параметров. */
    public OcrOptions(boolean enabled, String languages, int timeoutSeconds, int dpi,
                      int pageSegMode, boolean denoise, boolean bookLayout) {
        this(enabled, languages, timeoutSeconds, dpi, pageSegMode, denoise, bookLayout, false);
    }

    /** Возвращает включённый автоматический OCR с поставляемыми русской и английской моделями. */
    public static OcrOptions defaults() { return new OcrOptions(true, "rus+eng", 120, 300, 3, false, false, true); }

    /** Создаёт копию настроек с явно заданным переключателем OCR. */
    public OcrOptions withEnabled(boolean value) {
        return new OcrOptions(value, languages, timeoutSeconds, dpi, pageSegMode, denoise, bookLayout, automatic, tessdataDirectory);
    }

    /** Выбирает языки явно и добавляет папку моделей к встроенным ресурсам. */
    public OcrOptions withTessdata(Path directory, String languages) {
        return new OcrOptions(enabled, languages, timeoutSeconds, dpi, pageSegMode, denoise, bookLayout, false, directory);
    }

    /** Ограничивает язык именем файла и требует папку для выбора внешней модели. */
    private static void validateLanguages(String languages, boolean external) {
        if (languages == null || !languages.matches("[a-z][a-z0-9_]*(?:\\+[a-z][a-z0-9_]*)*")) {
            throw new IllegalArgumentException("Invalid OCR language codes; separate codes with +");
        }
        if (!external && !Arrays.stream(languages.split("\\+")).allMatch(BundledModels::includes)) {
            throw new IllegalArgumentException("Bundled OCR languages are rus and eng; set --ocr-tessdata for other languages");
        }
    }
}
