package ru.javacraft.pdfmarkdown.ocr.layout;

import ru.javacraft.pdfmarkdown.model.Layout.Box;
import ru.javacraft.pdfmarkdown.model.Layout.TableBlock;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.Word;
import ru.javacraft.pdfmarkdown.render.TableRenderer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/** Восстанавливает числовые таблицы по геометрии слов на сканах с небольшим наклоном. */
final class OcrBorderlessTables {
    private static final Pattern DASH = Pattern.compile("[-–—]");
    private static final float COLUMN_GAP = 12;

    /** Запрещает создание экземпляров детектора. */
    private OcrBorderlessTables() { }

    /** Перебирает небольшие наклоны и исключает повторные находки одной и той же таблицы. */
    static List<TableBlock> detect(OcrPage page) {
        List<Word> recognized = page.paragraphs().stream().flatMap(paragraph -> paragraph.words().stream())
                .filter(OcrBorderlessTables::usable).toList();
        if (recognized.stream().filter(word -> OcrNumbers.isValue(word.text())).limit(5).count() < 5) return List.of();
        List<Float> heights = recognized.stream().map(word -> word.box().height()).sorted().toList();
        float height = heights.get(heights.size() / 2);
        float tolerance = Math.max(5, Math.min(7, height * .55f));
        List<Word> words = recognized.stream().filter(word -> word.box().height() >= height * .35f
                || DASH.matcher(word.text()).matches()).toList();
        List<Candidate> candidates = new ArrayList<>();
        for (int step = -6; step <= 6; step++) {
            findCandidates(rows(words, step * .006f, tolerance), candidates);
        }
        candidates.sort(Comparator.comparingInt(Candidate::score).reversed());
        List<TableBlock> tables = new ArrayList<>();
        for (Candidate candidate : candidates) {
            if (tables.stream().noneMatch(table -> table.box().intersects(candidate.table().box()))) tables.add(candidate.table());
        }
        return tables;
    }

    /** Игнорирует недостоверные слова и отдельные артефакты пунктуации. */
    private static boolean usable(Word word) {
        return word.confidence() >= 35 && (word.text().codePoints().anyMatch(Character::isLetterOrDigit)
                || word.text().equals("#") || DASH.matcher(word.text()).matches());
    }

    /** Группирует слова по вертикальному центру после компенсации наклона. */
    private static List<Row> rows(List<Word> words, float slope, float tolerance) {
        List<Word> ordered = words.stream().sorted(Comparator.comparingDouble(word -> ordinate(word.box(), slope))).toList();
        List<Row> result = new ArrayList<>();
        for (Word word : ordered) {
            float y = ordinate(word.box(), slope);
            if (result.isEmpty() || y - result.get(result.size() - 1).y > tolerance) result.add(new Row(y));
            result.get(result.size() - 1).add(word, y);
        }
        return result;
    }

    /** Проецирует центр прямоугольника без изменения координат исходных слов. */
    private static float ordinate(Box box, float slope) {
        return ((box.top() + box.bottom()) - slope * (box.left() + box.right())) / 2;
    }

    /** Проверяет только заголовки с несколькими разнесёнными текстовыми подписями. */
    private static void findCandidates(List<Row> rows, List<Candidate> candidates) {
        for (int index = 0; index + 3 < rows.size(); index++) {
            List<Cell> header = headerCells(rows.get(index));
            if (header.size() < 3 || header.size() > 8) continue;
            if (header.stream().filter(cell -> cell.text().codePoints().anyMatch(Character::isLetter)).count() < 2) continue;
            if (header.stream().anyMatch(cell -> cell.isValue())) continue;
            Candidate candidate = readTable(rows, index, header);
            if (candidate != null) candidates.add(candidate);
        }
    }

    /** Объединяет соседние слова заголовка в подписи колонок. */
    private static List<Cell> headerCells(Row row) {
        List<Cell> cells = new ArrayList<>();
        for (Word word : row.ordered()) {
            if (cells.isEmpty() || word.box().left() - cells.get(cells.size() - 1).box.right() >= COLUMN_GAP) {
                cells.add(new Cell());
            }
            cells.get(cells.size() - 1).add(word);
        }
        return cells;
    }

    /** Читает последовательные строки с выровненными числовыми ячейками. */
    private static Candidate readTable(List<Row> rows, int start, List<Cell> header) {
        List<List<String>> values = new ArrayList<>();
        values.add(header.stream().map(Cell::text).toList());
        Box bounds = rows.get(start).box();
        float previous = rows.get(start).y;
        int score = 0;
        for (Row row : rows.subList(start + 1, rows.size())) {
            if (row.y - previous > 28) break;
            List<Cell> cells = cells(row, header);
            int matches = matches(cells, header, values.size() > 3);
            if (matches == 0) break;
            score += matches;
            values.add(cells.stream().map(Cell::text).toList());
            bounds = bounds.union(row.box());
            previous = row.y;
        }
        if (values.size() < 4) return null;
        return new Candidate(new TableBlock(bounds, TableRenderer.render(values), true), score);
    }

    /** Назначает слова колонкам по промежуткам между подписями. */
    private static List<Cell> cells(Row row, List<Cell> header) {
        List<Cell> cells = new ArrayList<>(header.size());
        for (Cell ignored : header) cells.add(new Cell());
        int column = 0;
        for (Word word : row.ordered()) {
            while (column + 1 < header.size() && word.box().left() > boundary(header, column)) column++;
            cells.get(column).add(word);
        }
        return cells;
    }

    /** Сохраняет место для длинного текста в широкой колонке перед коротким числом. */
    private static float boundary(List<Cell> header, int column) {
        float right = header.get(column + 1).box.left();
        return Math.max((header.get(column).box.right() + right) / 2, right - 32);
    }

    /** Проверяет выравнивание по левому или правому краю и наличие чисел в теле строки. */
    private static int matches(List<Cell> cells, List<Cell> header, boolean confirmed) {
        if (cells.get(0).box == null || !aligned(cells.get(0).box, header.get(0).box)) return 0;
        int values = 0;
        int filled = 0;
        for (int column = 1; column < cells.size(); column++) {
            Cell cell = cells.get(column);
            if (cell.box == null || !aligned(cell.box, header.get(column).box)) continue;
            if (cell.isValue()) {
                values++;
                filled++;
            } else if (DASH.matcher(cell.text()).matches()) {
                filled++;
            }
        }
        int minimum = Math.max(2, cells.size() - 2);
        return values > 0 && filled >= minimum - (confirmed ? 1 : 0) ? filled + 1 : 0;
    }

    /** Учитывает как левое, так и правое выравнивание текста. */
    private static boolean aligned(Box cell, Box header) {
        return Math.min(Math.abs(cell.left() - header.left()), Math.abs(cell.right() - header.right())) <= 20;
    }

    private record Candidate(TableBlock table, int score) { }

    private static final class Row {
        private final List<Word> words = new ArrayList<>();
        private float y;

        /** Инициализирует центр новой строки. */
        private Row(float y) { this.y = y; }

        /** Уточняет среднюю высоту при добавлении слова. */
        private void add(Word word, float ordinate) {
            words.add(word);
            y += (ordinate - y) / words.size();
        }

        /** Возвращает слова в визуальном порядке слева направо. */
        private List<Word> ordered() {
            return words.stream().sorted(Comparator.comparingDouble(word -> word.box().left())).toList();
        }

        /** Охватывает слова строки в исходных координатах страницы. */
        private Box box() { return words.stream().map(Word::box).reduce(Box::union).orElseThrow(); }
    }

    private static final class Cell {
        private final List<Word> words = new ArrayList<>();
        private Box box;

        /** Расширяет область ячейки при добавлении слова. */
        private void add(Word word) {
            words.add(word);
            box = box == null ? word.box() : box.union(word.box());
        }

        /** Сохраняет исходный текст слова и пробелы между словами. */
        private String text() { return String.join(" ", words.stream().map(Word::text).toList()); }

        /** Допускает пробелы между группами разрядов и рядом со знаком валюты. */
        private boolean isValue() { return OcrNumbers.isValue(text()); }
    }
}
