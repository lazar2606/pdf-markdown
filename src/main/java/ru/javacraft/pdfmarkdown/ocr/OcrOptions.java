package ru.javacraft.pdfmarkdown.ocr;

import java.util.Arrays;
import java.util.Set;

/** Настройки встроенного OCR; нативные библиотеки и языковые модели поставляются с модулем. */
public record OcrOptions(boolean enabled, String languages, int timeoutSeconds, int dpi,
                         int pageSegMode, boolean denoise, boolean bookLayout, boolean automatic) {
    private static final Set<String> BUNDLED_LANGUAGES = Set.of("rus", "eng");
    private static final Set<Integer> PAGE_MODES = Set.of(3, 4, 6, 11);

    /** Проверяет наличие выбранных языков в комплекте и ограничения распознавания. */
    public OcrOptions {
        validateLanguages(languages);
        if (!PAGE_MODES.contains(pageSegMode)) throw new IllegalArgumentException("OCR PSM must be 3, 4, 6 or 11");
        if (bookLayout && pageSegMode != 3) throw new IllegalArgumentException("Book layout requires OCR PSM 3");
        if (timeoutSeconds < 1 || timeoutSeconds > 600 || dpi < 72 || dpi > 300) {
            throw new IllegalArgumentException("OCR timeout must be 1..600 seconds; DPI must be 72..300");
        }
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
        return new OcrOptions(value, languages, timeoutSeconds, dpi, pageSegMode, denoise, bookLayout, automatic);
    }

    /** Разрешает только поставляемые в ресурсах языки, не обращаясь к файлам системы. */
    private static void validateLanguages(String languages) {
        if (languages == null || !languages.matches("[a-z]+(?:\\+[a-z]+)*")
                || !Arrays.stream(languages.split("\\+")).allMatch(BUNDLED_LANGUAGES::contains)) {
            throw new IllegalArgumentException("Bundled OCR languages are rus and eng; use rus, eng or rus+eng");
        }
    }
}
