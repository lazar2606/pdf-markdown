package ru.javacraft.pdfmarkdown.extraction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import static ru.javacraft.pdfmarkdown.model.Layout.*;

/** Собирает символы в строки, разделяя колонки по широким промежуткам. */
public final class LineExtractor {
    private static final Pattern LIST_MARKER = Pattern.compile("(?:[•●▪◦‣*+\\-]|\\d{1,4}[.)])");
    /** Запрещает создание экземпляров алгоритма сборки строк. */
    private LineExtractor() { }

    /** Возвращает строки с отдельными сегментами по разные стороны колонок. */
    public static List<Line> lines(List<Glyph> glyphs) {
        return lines(glyphs, false);
    }

    /** Соединяет отдельный маркер списка с началом того же пункта на одной базовой линии. */
    public static List<Line> textLines(List<Glyph> glyphs) {
        return lines(glyphs, true);
    }

    /** Сохраняет переносы внутри ячейки, включая выровненные по ширине строки. */
    static List<Line> cellLines(List<Glyph> glyphs) {
        List<Line> result = new ArrayList<>();
        for (List<Glyph> row : rows(glyphs)) {
            row.sort(Comparator.comparingDouble(glyph -> glyph.box().left()));
            addLine(result, row);
        }
        return result;
    }

    /** Применяет правила разбивки строк для выбранного этапа анализа. */
    private static List<Line> lines(List<Glyph> glyphs, boolean joinListMarker) {
        List<Line> result = new ArrayList<>();
        for (List<Glyph> row : rows(glyphs)) splitRow(row, result, joinListMarker);
        return result;
    }

    /** Группирует символы с близкой базовой линией. */
    private static List<List<Glyph>> rows(List<Glyph> glyphs) {
        List<Glyph> sorted = glyphs.stream().sorted(Comparator.comparingDouble((Glyph g) -> g.box().bottom())
                .thenComparingDouble(g -> g.box().left())).toList();
        List<List<Glyph>> rows = new ArrayList<>();
        for (Glyph glyph : sorted) {
            List<Glyph> row = rows.isEmpty() ? null : rows.get(rows.size() - 1);
            if (row == null || Math.abs(row.get(0).box().bottom() - glyph.box().bottom()) > Math.max(2, glyph.size() * .22f)) {
                row = new ArrayList<>();
                rows.add(row);
            }
            row.add(glyph);
        }
        return rows;
    }

    /** Разбивает одну базовую линию по широким межколоночным промежуткам. */
    private static void splitRow(List<Glyph> row, List<Line> result, boolean joinListMarker) {
        row.sort(Comparator.comparingDouble(g -> g.box().left()));
        List<Glyph> segment = new ArrayList<>();
        Glyph previous = null;
        for (Glyph glyph : row) {
            boolean gap = previous != null && glyph.box().left() - previous.box().right() > Math.max(18, glyph.space() * 4);
            if (gap && !(joinListMarker && LIST_MARKER.matcher(plainText(segment).strip()).matches())) {
                addLine(result, segment);
                segment = new ArrayList<>();
            }
            segment.add(glyph);
            previous = glyph;
        }
        addLine(result, segment);
    }

    /** Проверяет отдельно стоящий номер с точкой или скобкой. */
    static boolean isNumberedMarker(String value) { return value.matches("\\d{1,4}[.)]"); }

    /** Добавляет непустой сегмент с общими геометрическими и шрифтовыми признаками. */
    private static void addLine(List<Line> result, List<Glyph> glyphs) {
        if (glyphs.isEmpty()) return;
        String plain = plainText(glyphs).strip();
        if (plain.isEmpty()) return;
        Box box = glyphs.stream().map(Glyph::box).reduce(Box::union).orElseThrow();
        float size = (float) glyphs.stream().mapToDouble(Glyph::size).average().orElse(10);
        boolean bold = glyphs.stream().filter(g -> !g.text().isBlank() && g.bold()).count() > glyphs.size() * .65;
        boolean mono = glyphs.stream().filter(Glyph::mono).count() > glyphs.size() * .8;
        result.add(new Line(List.copyOf(glyphs), box, size, bold, mono, plain));
    }

    /** Собирает текст сегмента, восстанавливая пробелы между символами. */
    private static String plainText(List<Glyph> glyphs) {
        StringBuilder text = new StringBuilder();
        Glyph previous = null;
        for (Glyph glyph : glyphs) {
            if (needsSpace(previous, glyph)) text.append(' ');
            text.append(glyph.text());
            previous = glyph;
        }
        return text.toString();
    }

    /** Определяет, требуется ли пробел между соседними символами. */
    public static boolean needsSpace(Glyph previous, Glyph next) {
        return previous != null && !previous.text().endsWith(" ") && !next.text().startsWith(" ")
                && next.box().left() - previous.box().right() > Math.max(1, next.space() * .35f);
    }
}
