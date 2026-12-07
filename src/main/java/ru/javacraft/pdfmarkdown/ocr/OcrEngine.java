package ru.javacraft.pdfmarkdown.ocr;

import ru.javacraft.pdfmarkdown.model.Layout.Glyph;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

@FunctionalInterface
public interface OcrEngine {
    /** Распознаёт изображение и возвращает слова в PDF-координатах видимой страницы. */
    List<Glyph> recognize(Path image, OcrOptions options) throws IOException;

    /** Сохраняет совместимость подключаемых движков, не предоставляющих книжную разметку. */
    default OcrPage recognizePage(Path image, OcrOptions options) throws IOException {
        return OcrPage.text(recognize(image, options));
    }

    /** Позволяет движку сохранять числовые ячейки области без фильтрации книжных колонтитулов. */
    default OcrPage recognizeRegion(Path image, OcrOptions options) throws IOException {
        return recognizePage(image, options);
    }

    /** Сообщает о преобладании бокового текста; подключаемый движок может оставить ориентацию исходной. */
    default boolean isSideways(Path image, OcrOptions options) throws IOException { return false; }
}
