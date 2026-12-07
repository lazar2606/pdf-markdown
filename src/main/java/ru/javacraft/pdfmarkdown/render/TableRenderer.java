package ru.javacraft.pdfmarkdown.render;

import java.util.List;

public final class TableRenderer {
    /** Запрещает создание экземпляров форматировщика таблиц. */
    private TableRenderer() { }

    /** Формирует GFM-таблицу, используя первую строку в качестве заголовка. */
    public static String render(List<List<String>> rows) {
        int columns = rows.stream().mapToInt(List::size).max().orElse(0);
        StringBuilder output = new StringBuilder();
        for (int index = 0; index < rows.size(); index++) {
            appendRow(output, rows.get(index), columns);
            if (index == 0) output.append("|" + " --- |".repeat(columns)).append('\n');
        }
        return output.toString().stripTrailing();
    }

    /** Дополняет неполную строку пустыми ячейками до общей ширины таблицы. */
    private static void appendRow(StringBuilder output, List<String> row, int columns) {
        output.append("| ");
        for (int column = 0; column < columns; column++) {
            output.append(column < row.size() ? Markdown.cell(row.get(column)) : "").append(" | ");
        }
        output.append('\n');
    }
}
