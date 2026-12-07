package ru.javacraft.pdfmarkdown.ocr.layout;

import ru.javacraft.pdfmarkdown.model.Layout.Box;
import java.util.List;

/** Хранит изображения и области декоративного или вертикального текста из анализа страницы. */
public record OcrRegions(List<Box> pictures, List<Box> excluded) {
    /** Отделяет координаты регионов от жизненного цикла нативного итератора. */
    public OcrRegions {
        pictures = List.copyOf(pictures);
        excluded = List.copyOf(excluded);
    }
}
