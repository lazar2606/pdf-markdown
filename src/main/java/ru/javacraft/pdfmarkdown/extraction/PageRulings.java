package ru.javacraft.pdfmarkdown.extraction;

import org.apache.pdfbox.pdmodel.PDPage;
import ru.javacraft.pdfmarkdown.model.Layout.Box;
import technology.tabula.Ruling;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;

/** Собирает видимые обводки и тонкие заливки, которыми PDF рисует границы таблиц. */
final class PageRulings {
    private final List<Ruling> values = new ArrayList<>();

    /** Возвращает линии в координатах видимой страницы. */
    List<Ruling> values() { return List.copyOf(values); }

    /** Преобразует тонкую полосу в осевую линию, пропуская цветной фон ячеек и строк. */
    void filled(Box box) {
        float x = (box.left() + box.right()) / 2;
        float y = (box.top() + box.bottom()) / 2;
        if (box.height() <= 2 && box.width() >= 4) values.add(new Ruling(y, box.left(), box.width(), 0));
        if (box.width() <= 2 && box.height() >= 4) values.add(new Ruling(box.top(), x, 0, box.height()));
    }

    /** Записывает прямые участки обводки, включая замыкающую линию прямоугольника. */
    void stroked(PDPage page, GeneralPath path) {
        float[] points = new float[6];
        float x = 0, y = 0, startX = 0, startY = 0;
        for (PathIterator iterator = path.getPathIterator(null); !iterator.isDone(); iterator.next()) {
            switch (iterator.currentSegment(points)) {
                case PathIterator.SEG_MOVETO -> { startX = x = points[0]; startY = y = points[1]; }
                case PathIterator.SEG_LINETO -> {
                    segment(page, x, y, points[0], points[1]);
                    x = points[0]; y = points[1];
                }
                case PathIterator.SEG_CLOSE -> { segment(page, x, y, startX, startY); x = startX; y = startY; }
                case PathIterator.SEG_QUADTO -> { x = points[2]; y = points[3]; }
                case PathIterator.SEG_CUBICTO -> { x = points[4]; y = points[5]; }
                default -> throw new IllegalStateException("Unknown PDF path segment");
            }
        }
    }

    /** Сохраняет только горизонтальные и вертикальные отрезки внутри видимой области. */
    private void segment(PDPage page, float x0, float y0, float x1, float y1) {
        if (x0 != x1 && y0 != y1) return;
        Box box = PageGraphics.displayBox(page, Math.min(x0, x1), Math.min(y0, y1),
                Math.max(x0, x1), Math.max(y0, y1));
        if (box.width() >= 4) values.add(new Ruling(box.top(), box.left(), box.width(), 0));
        if (box.height() >= 4) values.add(new Ruling(box.top(), box.left(), 0, box.height()));
    }
}
