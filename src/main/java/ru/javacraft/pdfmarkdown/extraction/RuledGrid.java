package ru.javacraft.pdfmarkdown.extraction;

import ru.javacraft.pdfmarkdown.render.TableRenderer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;
import static ru.javacraft.pdfmarkdown.model.Layout.*;

/** Восстанавливает прямоугольную сетку по границам и привязывает символы к отдельным ячейкам. */
final class RuledGrid {
    private final List<Float> xs;
    private final List<Float> ys;
    private final int[][] owners;
    private final List<Entry> entries = new ArrayList<>();
    private boolean merged;

    /** Создаёт сетку по упорядоченным координатам смежных границ. */
    private RuledGrid(List<Float> xs, List<Float> ys) {
        this.xs = xs;
        this.ys = ys;
        owners = new int[ys.size() - 1][xs.size() - 1];
        for (int[] row : owners) Arrays.fill(row, -1);
    }

    /** Проверяет перекрытия и пропуски в сетке до использования её для удаления обычного текста. */
    static RuledGrid from(List<Box> cells) {
        List<Float> xs = boundaries(cells, true), ys = boundaries(cells, false);
        if (xs.size() < 3 || ys.size() < 3 || (long) xs.size() * ys.size() > 1_000_000) return null;
        RuledGrid grid = new RuledGrid(xs, ys);
        for (Box cell : cells) {
            if (!grid.add(cell)) return null;
        }
        return grid.complete() ? grid : null;
    }

    /** Извлекает уникальные координаты уже совмещённых границ. */
    private static List<Float> boundaries(List<Box> cells, boolean horizontal) {
        return cells.stream().flatMap(cell -> horizontal ? Stream.of(cell.left(), cell.right())
                : Stream.of(cell.top(), cell.bottom())).distinct().sorted().toList();
    }

    /** Отмечает все позиции исходной ячейки, включая область объединения. */
    private boolean add(Box cell) {
        int top = Collections.binarySearch(ys, cell.top()), bottom = Collections.binarySearch(ys, cell.bottom());
        int left = Collections.binarySearch(xs, cell.left()), right = Collections.binarySearch(xs, cell.right());
        if (top >= bottom || left >= right) return false;
        for (int row = top; row < bottom; row++) {
            for (int column = left; column < right; column++) {
                if (owners[row][column] != -1) return false;
                owners[row][column] = entries.size();
            }
        }
        merged |= bottom - top > 1 || right - left > 1;
        entries.add(new Entry(top, left, new ArrayList<>()));
        return true;
    }

    /** Проверяет, что каждый участок найденного прямоугольника принадлежит ячейке. */
    private boolean complete() {
        return Arrays.stream(owners).noneMatch(row -> Arrays.stream(row).anyMatch(index -> index < 0));
    }

    /** Возвращает границу сетки в координатах символов PDF. */
    Box bounds() { return new Box(xs.get(0), ys.get(0), xs.get(xs.size() - 1), ys.get(ys.size() - 1)); }

    /** Относит каждый символ к одной ячейке по центру его рамки. */
    void addGlyphs(List<Glyph> glyphs) {
        Box bounds = bounds();
        for (Glyph glyph : glyphs) {
            if (!bounds.containsCenter(glyph.box())) continue;
            Box box = glyph.box();
            int row = interval(ys, (box.top() + box.bottom()) / 2);
            int column = interval(xs, (box.left() + box.right()) / 2);
            entries.get(owners[row][column]).glyphs().add(glyph);
        }
    }

    /** Отдаёт пограничный символ следующей ячейке, а на внешней границе — последней. */
    private static int interval(List<Float> bounds, float coordinate) {
        int index = Collections.binarySearch(bounds, coordinate);
        return index >= 0 ? Math.min(index, bounds.size() - 2) : -index - 2;
    }

    /** Выводит объединённые ячейки в верхней левой позиции и сохраняет пустые значения. */
    TableBlock render(List<Link> links) {
        List<List<String>> rows = new ArrayList<>();
        for (int[] owner : owners) rows.add(new ArrayList<>(Collections.nCopies(owner.length, "")));
        boolean blank = false, hasText = false;
        for (Entry entry : entries) {
            String value = TableRenderer.cell(LineExtractor.cellLines(entry.glyphs()), links);
            blank |= value.isBlank();
            hasText |= !value.isBlank();
            rows.get(entry.row()).set(entry.column(), value);
        }
        return hasText ? new TableBlock(bounds(), TableRenderer.renderFormatted(rows), merged || blank) : null;
    }

    private record Entry(int row, int column, List<Glyph> glyphs) { }
}
