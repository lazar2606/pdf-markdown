package ru.javacraft.pdfmarkdown.ocr;

import org.apache.pdfbox.pdmodel.PDPage;
import ru.javacraft.pdfmarkdown.extraction.PageGraphics;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import java.io.IOException;
import java.nio.file.Path;

/** Выбирает настройки по содержимому отдельной страницы, не требуя категории документа. */
final class AutomaticOcr {
    /** Запрещает создание экземпляров стратегии. */
    private AutomaticOcr() { }

    /** Читает реальное разрешение нарисованного скана, включая изображения во вложенных формах. */
    static int dpi(PDPage page) throws IOException {
        PageGraphics graphics = new PageGraphics(page);
        graphics.processPage(page);
        return graphics.scanDpi();
    }

    /** Для шумных разрозненных блоков выбирает поиск слов, для чистой страницы — анализ структуры. */
    static OcrOptions select(Path image, OcrOptions requested, int dpi) throws IOException {
        boolean noisy = ScanNoise.detected(image);
        return new OcrOptions(true, requested.languages(), requested.timeoutSeconds(), dpi,
                noisy ? 11 : 3, noisy, !noisy, false, requested.tessdataDirectory());
    }

    /** Повторяет шумный преимущественно английский скан одной моделью, уменьшая подмены букв кириллицей. */
    static boolean englishRetry(OcrPage page, OcrOptions selected) {
        if (!selected.denoise() || !(selected.languages().equals("rus+eng") || selected.languages().equals("eng+rus"))) return false;
        String text = String.join("", page.glyphs().stream().map(word -> word.text()).toList());
        long latin = text.codePoints().filter(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN).count();
        long cyrillic = text.codePoints().filter(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.CYRILLIC).count();
        return latin >= 30 && cyrillic < latin * .1;
    }
}
