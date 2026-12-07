package ru.javacraft.pdfmarkdown.ocr;

import org.bytedeco.tesseract.ResultIterator;
import org.bytedeco.tesseract.TessBaseAPI;
import ru.javacraft.pdfmarkdown.model.Layout.Box;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrRegions;
import java.util.ArrayList;
import java.util.List;
import static org.bytedeco.tesseract.global.tesseract.*;

/** Копирует геометрию иллюстраций до освобождения результатов Tesseract. */
final class OcrRegionReader {
    /** Запрещает создание экземпляров читателя регионов. */
    private OcrRegionReader() { }

    /** Обходит блоки, освобождая принадлежащий вызывающему коду C++-итератор. */
    static OcrRegions read(TessBaseAPI api, int dpi) {
        List<Box> pictures = new ArrayList<>();
        List<Box> excluded = new ArrayList<>();
        ResultIterator iterator = api.GetIterator();
        if (iterator == null || iterator.isNull()) return new OcrRegions(pictures, excluded);
        try {
            do { append(iterator, dpi, pictures, excluded); } while (iterator.Next(RIL_BLOCK));
        } finally {
            TessResultIteratorDelete(iterator);
        }
        return new OcrRegions(pictures, excluded);
    }

    /** Не пытается читать надписи внутри фотографий и вертикальные боковые колонтитулы. */
    private static void append(ResultIterator iterator, int dpi, List<Box> pictures, List<Box> excluded) {
        int type = iterator.BlockType();
        boolean image = type == PT_FLOWING_IMAGE || type == PT_HEADING_IMAGE || type == PT_PULLOUT_IMAGE;
        if (!image && type != PT_VERTICAL_TEXT) return;
        int[] left = {0}, top = {0}, right = {0}, bottom = {0};
        if (!iterator.BoundingBox(RIL_BLOCK, left, top, right, bottom)) return;
        float scale = 72f / dpi;
        Box box = new Box(left[0] * scale, top[0] * scale, right[0] * scale, bottom[0] * scale);
        if (image) pictures.add(box);
        excluded.add(box);
    }
}
