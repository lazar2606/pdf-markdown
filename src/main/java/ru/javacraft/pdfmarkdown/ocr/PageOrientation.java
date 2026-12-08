package ru.javacraft.pdfmarkdown.ocr;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import ru.javacraft.pdfmarkdown.ConversionOptions;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import java.io.IOException;
import java.nio.file.Path;

/** Приводит боковой скан к общей системе координат текста, таблиц и иллюстраций. */
final class PageOrientation {
    /** Запрещает создание экземпляров корректора. */
    private PageOrientation() { }

    /** Меняет только загруженную страницу, не перезаписывая исходный PDF. */
    static int correct(PDDocument document, int number, Path image, ConversionOptions options,
                       int dpi, OcrEngine engine) throws IOException {
        OcrOptions probe = new OcrOptions(true, options.ocr().languages(), options.ocr().timeoutSeconds(),
                dpi, 3, false, false, false, options.ocr().tessdataDirectory());
        if (!engine.isSideways(image, probe)) return 0;
        PDPage page = document.getPage(number - 1);
        int original = page.getRotation();
        double right = score(document, number, image, options, probe, engine, original + 90);
        double left = score(document, number, image, options, probe, engine, original + 270);
        int correction = Math.max(right, left) >= 200 && Math.max(right, left) > Math.min(right, left) * 1.5
                ? (right > left ? 90 : 270) : 0;
        page.setRotation((original + correction) % 360);
        OcrPageRenderer.write(document, number, image, options, dpi);
        return correction;
    }

    /** Сравнивает объём достоверного текста в двух горизонтальных ориентациях. */
    private static double score(PDDocument document, int number, Path image, ConversionOptions options,
                                OcrOptions probe, OcrEngine engine, int rotation) throws IOException {
        document.getPage(number - 1).setRotation(rotation % 360);
        OcrPageRenderer.write(document, number, image, options, probe.dpi());
        OcrPage result = engine.recognizeRegion(image, probe);
        return result.paragraphs().stream().flatMap(paragraph -> paragraph.words().stream())
                .mapToDouble(word -> Math.max(0, word.confidence() - 40)
                        * word.text().codePoints().filter(Character::isLetterOrDigit).count()).sum();
    }
}
