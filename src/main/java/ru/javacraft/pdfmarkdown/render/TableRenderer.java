package ru.javacraft.pdfmarkdown.render;

import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import static ru.javacraft.pdfmarkdown.model.Layout.*;

public final class TableRenderer {
    private static final Pattern XPATH_START = Pattern.compile("/?[A-Za-z_][\\w.-]*:[A-Za-z_][\\w.-]*(?:/|\\[).*");
    /** Запрещает создание экземпляров форматировщика таблиц. */
    private TableRenderer() { }

    /** Формирует GFM-таблицу, используя первую строку в качестве заголовка. */
    public static String render(List<List<String>> rows) {
        return render(rows, Markdown::cell);
    }

    /** Форматирует ячейки из строк PDF с теми же ссылками и экранированием, что и обычный текст. */
    public static String cell(List<Line> lines, List<Link> links) {
        if (lines.size() > 1 && XPATH_START.matcher(lines.get(0).text()).matches()) return joinXPath(lines, links);
        return String.join("<br>", lines.stream().map(line -> InlineRenderer.render(line, links, false)).toList());
    }

    /** Убирает визуальные переносы XPath, сохраняя исходные пробелы между его частями. */
    private static String joinXPath(List<Line> lines, List<Link> links) {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < lines.size(); index++) {
            Line line = lines.get(index);
            if (index > 0) text.append(xpathSeparator(lines.get(index - 1), line));
            text.append(InlineRenderer.render(line, links, false));
        }
        return text.toString();
    }

    /** Проверяет пробелы по символам PDF и сохраняет перенос перед отдельным выражением. */
    private static String xpathSeparator(Line previous, Line next) {
        String last = previous.glyphs().get(previous.glyphs().size() - 1).text();
        String first = next.glyphs().get(0).text();
        if (!last.equals(last.stripTrailing()) || !first.equals(first.stripLeading())) {
            return XPATH_START.matcher(next.text()).matches() && previous.text().endsWith("]") ? "<br>" : " ";
        }
        return "";
    }

    /** Формирует таблицу из уже экранированных ячеек со ссылками. */
    public static String renderFormatted(List<List<String>> rows) {
        return render(rows, UnaryOperator.identity());
    }

    /** Формирует строки таблицы и разделитель заголовка. */
    private static String render(List<List<String>> rows, UnaryOperator<String> cell) {
        int columns = rows.stream().mapToInt(List::size).max().orElse(0);
        StringBuilder output = new StringBuilder();
        for (int index = 0; index < rows.size(); index++) {
            appendRow(output, rows.get(index), columns, cell);
            if (index == 0) output.append("|" + " --- |".repeat(columns)).append('\n');
        }
        return output.toString().stripTrailing();
    }

    /** Дополняет неполную строку пустыми ячейками до общей ширины таблицы. */
    private static void appendRow(StringBuilder output, List<String> row, int columns, UnaryOperator<String> cell) {
        output.append('|');
        for (int column = 0; column < columns; column++) {
            output.append(' ').append(column < row.size() ? cell.apply(row.get(column)) : "").append(" |");
        }
        output.append('\n');
    }
}
