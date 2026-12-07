package ru.javacraft.pdfmarkdown.ocr;

import org.bytedeco.tesseract.PageIterator;
import org.bytedeco.tesseract.TessBaseAPI;
import static org.bytedeco.tesseract.global.tesseract.*;

/** Отличает целиком боковую страницу от небольшой повёрнутой надписи или отдельной таблицы. */
final class TextDirection {
    /** Запрещает создание экземпляров анализатора. */
    private TextDirection() { }

    /** Требует убедительного преобладания вертикальных строк по занимаемой площади. */
    static boolean sideways(TessBaseAPI api) {
        PageIterator iterator = api.AnalyseLayout();
        if (iterator == null || iterator.isNull()) return false;
        long horizontal = 0, vertical = 0;
        int lines = 0;
        try {
            do {
                int[] x = {0}, y = {0}, right = {0}, bottom = {0};
                if (!iterator.BoundingBox(RIL_TEXTLINE, x, y, right, bottom)) continue;
                long width = right[0] - x[0], height = bottom[0] - y[0];
                if (height > width * 2) { vertical += width * height; lines++; }
                else horizontal += width * height;
            } while (iterator.Next(RIL_TEXTLINE));
            return lines >= 6 && vertical > 9 * horizontal;
        } finally { TessPageIteratorDelete(iterator); }
    }
}
