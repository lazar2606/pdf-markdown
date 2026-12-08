package ru.javacraft.pdfmarkdown.ocr.layout;

import ru.javacraft.pdfmarkdown.model.Layout.TableBlock;
import ru.javacraft.pdfmarkdown.model.Layout.Box;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.Paragraph;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.TextLine;
import java.util.List;
import java.util.ArrayList;

/** Сохраняет уверенно выровненные таблицы отдельно от обычных абзацев и оглавлений. */
public final class OcrTables {
    /** Запрещает создание экземпляров фильтра. */
    private OcrTables() { }

    /** Требует минимум три колонки, не выдавая указатель с номерами страниц за таблицу. */
    public static List<TableBlock> select(OcrPage page, List<TableBlock> candidates) {
        return select(page, candidates, false);
    }

    /** Дополняет подтверждённые сетки таблицами, найденными по словам OCR. */
    public static List<TableBlock> select(OcrPage page, List<TableBlock> candidates, boolean detectBorderless) {
        List<TableBlock> result = new ArrayList<>(page.tables());
        if (page.isContents()) return List.copyOf(result);
        if (detectBorderless) append(result, OcrBorderlessTables.detect(page), page.pictures());
        append(result, candidates.stream().filter(table -> columns(table) >= 3).toList(), page.pictures());
        return List.copyOf(result);
    }

    /** Не заменяет таблицы с подтверждённой геометрией и не захватывает иллюстрации. */
    private static void append(List<TableBlock> result, List<TableBlock> candidates, List<Box> pictures) {
        for (TableBlock table : candidates) {
            if (result.stream().noneMatch(known -> known.box().intersects(table.box()))
                    && pictures.stream().noneMatch(box -> box.intersects(table.box()))) result.add(table);
        }
    }

    /** Считает колонки по строке разделителей, не учитывая экранированные вертикальные черты в тексте. */
    private static long columns(TableBlock table) {
        String separator = table.markdown().lines().skip(1).findFirst().orElse("");
        return separator.chars().filter(character -> character == '|').count() - 1;
    }

    /** Исключает только слова внутри таблиц, сохраняя остальные строки исходных абзацев. */
    public static OcrPage outside(OcrPage page, List<TableBlock> tables) {
        if (tables.isEmpty()) return page;
        List<Paragraph> paragraphs = page.paragraphs().stream().map(paragraph -> paragraph(paragraph, tables))
                .filter(paragraph -> !paragraph.lines().isEmpty()).toList();
        return new OcrPage(page.glyphs(), paragraphs, page.pictures(), page.tables(), page.lowConfidence());
    }

    /** Удаляет опустевшие строки, не объединяя разные абзацы страницы. */
    private static Paragraph paragraph(Paragraph paragraph, List<TableBlock> tables) {
        List<TextLine> lines = paragraph.lines().stream().map(line -> new TextLine(line.words().stream()
                .filter(word -> outside(word.box(), tables)).toList())).filter(line -> !line.words().isEmpty()).toList();
        return new Paragraph(lines);
    }

    /** Проверяет центр слова, чтобы не удалять текст рядом с границей ячейки. */
    private static boolean outside(Box box, List<TableBlock> tables) {
        return tables.stream().noneMatch(table -> table.box().contains((box.left() + box.right()) / 2,
                (box.top() + box.bottom()) / 2));
    }
}
