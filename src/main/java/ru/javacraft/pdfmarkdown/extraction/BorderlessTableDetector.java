package ru.javacraft.pdfmarkdown.extraction;

import ru.javacraft.pdfmarkdown.render.TableRenderer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static ru.javacraft.pdfmarkdown.model.Layout.*;

/** Консервативный поиск таблиц без рамок по стабильным колонкам и числовым значениям. */
final class BorderlessTableDetector {
    /** Создаёт независимый анализатор выравнивания строк страницы. */
    BorderlessTableDetector() { }

    /** Дополняет найденные таблицы, не затрагивая текст внутри уже известных рамок. */
    void detect(List<Line> lines, List<TableBlock> tables, List<Box> unconfirmed, List<Link> links) {
        List<List<Line>> rows = rows(available(lines, tables, unconfirmed));
        for (int start = 0; start < rows.size();) {
            List<Line> first = rows.get(start);
            if (first.size() < 2 || first.size() > 12) {
                start++;
                continue;
            }
            int end = endOfTable(rows, start);
            List<List<Line>> candidate = rows.subList(start, end);
            if (isTabular(candidate)) {
                tables.add(toTable(candidate, links));
                start = end;
            } else start++;
        }
    }

    /** Исключает текст известных таблиц и сортирует остальные сегменты по строкам. */
    private List<Line> available(List<Line> lines, List<TableBlock> tables, List<Box> unconfirmed) {
        return lines.stream().filter(line -> tables.stream().noneMatch(table -> table.box().intersects(line.box())))
                .filter(line -> unconfirmed.stream().noneMatch(box -> box.intersects(line.box())))
                .sorted(Comparator.comparingDouble((Line line) -> line.box().bottom())
                        .thenComparingDouble(line -> line.box().left())).toList();
    }

    /** Группирует соседние сегменты одной базовой линии в строку ячеек. */
    private List<List<Line>> rows(List<Line> lines) {
        List<List<Line>> rows = new ArrayList<>();
        for (Line line : lines) {
            if (rows.isEmpty() || Math.abs(rows.get(rows.size() - 1).get(0).box().bottom() - line.box().bottom()) > 3) {
                rows.add(new ArrayList<>());
            }
            rows.get(rows.size() - 1).add(line);
        }
        return rows;
    }

    /** Находит непрерывную последовательность строк с одинаковыми колонками. */
    private int endOfTable(List<List<Line>> rows, int start) {
        List<Line> first = rows.get(start);
        int end = start + 1;
        while (end < rows.size() && aligned(first, rows.get(end))
                && rows.get(end).get(0).box().top() - rows.get(end - 1).get(0).box().bottom() < first.get(0).size() * 2) end++;
        return end;
    }

    /** Проверяет совпадение числа колонок и их левых границ. */
    private boolean aligned(List<Line> first, List<Line> row) {
        if (first.size() != row.size()) return false;
        for (int column = 0; column < first.size(); column++) {
            if (Math.abs(first.get(column).box().left() - row.get(column).box().left()) > 5) return false;
        }
        return true;
    }

    /** Отбрасывает короткие последовательности и обычные текстовые колонки. */
    private boolean isTabular(List<List<Line>> rows) {
        boolean shortCells = rows.stream().flatMap(List::stream).allMatch(line -> line.text().length() <= 80);
        long numericCells = rows.stream().flatMap(List::stream).filter(line -> numeric(line.text())).count();
        return rows.size() >= 3 && shortCells && numericCells >= rows.size() - 1 && !numberedList(rows);
    }

    /** Отличает последовательные маркеры пунктов от первой числовой колонки. */
    private boolean numberedList(List<List<Line>> rows) {
        if (rows.get(0).size() != 2) return false;
        int previous = -1;
        for (List<Line> row : rows) {
            String marker = row.get(0).text();
            if (!LineExtractor.isNumberedMarker(marker) || numeric(row.get(1).text())) return false;
            int current = Integer.parseInt(marker.substring(0, marker.length() - 1));
            if (previous != -1 && current != previous + 1) return false;
            previous = current;
        }
        return true;
    }

    /** Проверяет числовое содержимое ячейки. */
    private boolean numeric(String text) { return text.matches("[$€£₽]?[-+]?\\d[\\d\\s.,:/%$€£₽-]*"); }

    /** Объединяет геометрию ячеек и формирует Markdown найденной таблицы. */
    private TableBlock toTable(List<List<Line>> rows, List<Link> links) {
        Box bounds = rows.get(0).get(0).box();
        List<List<String>> values = new ArrayList<>();
        for (List<Line> row : rows) {
            for (Line cell : row) bounds = bounds.union(cell.box());
            values.add(row.stream().map(line -> TableRenderer.cell(List.of(line), links)).toList());
        }
        return new TableBlock(bounds, TableRenderer.renderFormatted(values), false);
    }
}
