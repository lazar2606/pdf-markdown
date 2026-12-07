package ru.javacraft.pdfmarkdown.ocr.table;

import ru.javacraft.pdfmarkdown.extraction.LineExtractor;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.Word;
import ru.javacraft.pdfmarkdown.render.TableRenderer;
import java.util.ArrayList;
import java.util.List;
import java.awt.image.BufferedImage;
import java.io.IOException;

/** Раскладывает слова по реальным рамкам, сохраняя пустые ячейки и итоговые строки. */
final class GridCells {
    /** Запрещает создание экземпляров сборщика. */
    private GridCells() { }

    /** Строит Markdown по геометрии выбранной ориентации, а не по промежуткам между словами. */
    static String markdown(OcrPage page, GridImage image, int turn, int dpi, GridCellReader reader) throws IOException {
        List<Integer> xs = image.boundaries(turn, true), ys = image.boundaries(turn, false);
        List<Word> words = page.paragraphs().stream().flatMap(paragraph -> paragraph.words().stream()).toList();
        List<List<String>> rows = new ArrayList<>();
        BufferedImage rotated = image.rotated(turn);
        try {
            for (int row = 0; row < ys.size() - 1; row++) {
                List<String> cells = new ArrayList<>();
                for (int column = 0; column < xs.size() - 1; column++)
                    cells.add(read(words, image, turn, dpi, reader, rotated, xs, ys, row, column));
                rows.add(cells);
            }
            return TableRenderer.render(withoutNumbering(rows, ys));
        } finally { rotated.flush(); }
    }

    /** Уточняет сложную сетку, обрезая общий групповой заголовок над отдельной колонкой. */
    private static String read(List<Word> words, GridImage image, int turn, int dpi, GridCellReader reader,
                               BufferedImage source, List<Integer> xs, List<Integer> ys, int row, int column) throws IOException {
        int left = xs.get(column), right = xs.get(column + 1), top = ys.get(row), bottom = ys.get(row + 1);
        if (row == 0) top = image.headerTop(turn, left, top, right, bottom);
        String fallback = cell(words, left, top, right, bottom, dpi);
        return xs.size() > 6 ? reader.read(source, left, top, right, bottom, fallback) : fallback;
    }

    /** Убирает служебную нумерацию колонок после текстовой шапки, сохраняя номера на страницах продолжения. */
    static List<List<String>> withoutNumbering(List<List<String>> rows, List<Integer> boundaries) {
        if (rows.size() < 3 || rows.get(0).size() < 6) return rows;
        int height = boundaries.get(2) - boundaries.get(1);
        if (height * 2 >= boundaries.get(1) - boundaries.get(0)
                || height * 2 >= boundaries.get(3) - boundaries.get(2)) return rows;
        List<String> row = rows.get(1);
        int matches = 0;
        for (int index = 0; index < row.size(); index++) if (row.get(index).equals(Integer.toString(index + 1))) matches++;
        if (matches < row.size() * .7) return rows;
        List<List<String>> result = new ArrayList<>(rows);
        result.remove(1);
        return result;
    }

    /** Собирает строки одной ячейки, не перемещая текст через её границы. */
    private static String cell(List<Word> words, int left, int top, int right, int bottom, int dpi) {
        float scale = dpi / 72f;
        List<Word> contained = words.stream().filter(word -> {
            float x = (word.box().left() + word.box().right()) * scale / 2;
            float y = (word.box().top() + word.box().bottom()) * scale / 2;
            return x >= left && x < right && y >= top && y < bottom;
        }).toList();
        return String.join(" ", LineExtractor.lines(contained.stream().map(Word::glyph).toList()).stream()
                .map(line -> line.text().strip()).toList());
    }
}
