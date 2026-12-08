package ru.javacraft.pdfmarkdown.ocr;

import ru.javacraft.pdfmarkdown.ConversionException;
import java.io.IOException;
import java.io.InputStream;
import static ru.javacraft.pdfmarkdown.ConversionException.Reason.OCR_FAILED;

/** Читает поставляемые модели из classpath без зависимости от системных путей. */
public final class BundledModels {
    /** Запрещает создание экземпляров загрузчика встроенных моделей. */
    private BundledModels() { }

    /** Возвращает встроенную модель; произвольные имена ресурсов не допускаются. */
    public static byte[] read(String language) throws IOException {
        if (!includes(language)) {
            throw new ConversionException(OCR_FAILED, "Unsupported bundled OCR language: " + language);
        }
        try (InputStream resource = BundledModels.class.getResourceAsStream("/tessdata/" + language + ".traineddata")) {
            if (resource == null) throw new ConversionException(OCR_FAILED, "Bundled OCR model is missing: " + language);
            return resource.readAllBytes();
        }
    }

    /** Проверяет наличие модели в фиксированном наборе ресурсов. */
    static boolean includes(String language) { return "eng".equals(language) || "rus".equals(language); }
}
