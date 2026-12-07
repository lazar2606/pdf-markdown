package ru.javacraft.pdfmarkdown.extraction;

import ru.javacraft.pdfmarkdown.model.Layout.Box;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ImageRegions {
    /** Запрещает создание экземпляров алгоритма объединения иллюстраций. */
    private ImageRegions() { }

    /** Объединяет перекрывающиеся изображения и сортирует их сверху вниз. */
    public static List<Box> merge(List<Box> images) {
        List<Box> result = new ArrayList<>();
        for (Box image : images) result.add(mergeOverlaps(image, result));
        result.sort(Comparator.comparingDouble(Box::top).thenComparingDouble(Box::left));
        return result;
    }

    /** Расширяет область, пока она пересекается хотя бы с одной ранее найденной. */
    private static Box mergeOverlaps(Box image, List<Box> regions) {
        Box merged = image;
        boolean changed;
        do {
            changed = false;
            for (int index = 0; index < regions.size(); index++) {
                if (regions.get(index).intersects(merged)) {
                    merged = merged.union(regions.remove(index));
                    changed = true;
                    break;
                }
            }
        } while (changed);
        return merged;
    }
}
