package ru.javacraft.pdfmarkdown.ocr.table;

import ru.javacraft.pdfmarkdown.model.Layout.Box;
import java.util.List;

/** Содержит координаты непрерывных линий таблицы в пикселях исходного скана. */
public record RasterGrid(List<Integer> columns, List<Integer> rows) {
    /** Фиксирует отсортированные границы ячеек независимо от рабочего списка детектора. */
    public RasterGrid { columns = List.copyOf(columns); rows = List.copyOf(rows); }

    /** Переводит исходную область таблицы в PDF-пункты без изменения ориентации страницы. */
    public Box box(int dpi) {
        float scale = 72f / dpi;
        return new Box(columns.get(0) * scale, rows.get(0) * scale,
                columns.get(columns.size() - 1) * scale, rows.get(rows.size() - 1) * scale);
    }
}
