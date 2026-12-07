package ru.javacraft.pdfmarkdown.render;

import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.Paragraph;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.Word;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrTables;
import ru.javacraft.pdfmarkdown.output.RenderedAssets;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static ru.javacraft.pdfmarkdown.model.Layout.*;

/** Форматирует книжную страницу по абзацам OCR, вставляя найденные фотографии на свои места. */
public final class OcrBookRenderer {
    private final RenderedAssets assets;

    /** Использует общий экспорт изображений с теми же ограничениями ресурсов. */
    public OcrBookRenderer(RenderedAssets assets) { this.assets = assets; }

    /** Восстанавливает текст и иллюстрации, сохраняя ссылку на неизменённую исходную страницу. */
    public String render(int number, OcrPage page, float width, float height) throws IOException {
        return render(number, page, width, height, List.of());
    }

    /** Совмещает структурированный текст и иллюстрации с подтверждёнными табличными областями. */
    public String render(int number, OcrPage original, float width, float height, List<TableBlock> tables) throws IOException {
        OcrPage page = OcrTables.outside(original, tables);
        List<Block> blocks = OcrBookContents.matches(page) ? OcrBookContents.blocks(page) : paragraphs(page);
        for (TableBlock table : tables) blocks.add(new Block(table.box(), table.markdown(), Kind.TABLE));
        pictures(blocks, number, page.pictures(), width, height);
        StringBuilder markdown = new StringBuilder();
        List<Block> ordered = OcrBookContents.matches(page) ? blocks : ReadingOrder.order(blocks);
        for (Block block : ordered) markdown.append(block.markdown()).append("\n\n");
        return markdown + "[Исходный скан страницы " + number + "](" + assets.bookPreview(number) + ")\n\n";
    }

    /** Выделяет крупные заголовки относительно основного текста, соединяя номер главы с названием. */
    private List<Block> paragraphs(OcrPage page) {
        float body = bodyHeight(page);
        List<Block> blocks = new ArrayList<>();
        List<Paragraph> values = page.paragraphs();
        for (int index = 0; index < values.size(); index++) {
            int last = lastParagraph(values, index, body);
            Paragraph paragraph = combined(values, index, last);
            String text = OcrBookText.paragraph(paragraph);
            int level = heading(paragraph, text, body);
            if (chapter(OcrBookText.paragraph(values.get(index))) && last > index) {
                text = OcrBookText.paragraph(values.get(index)) + ". " + OcrBookText.paragraph(combined(values, index + 1, last));
                level = 1;
            }
            String formatted = level > 0 ? "#".repeat(level) + " " + Markdown.escape(text) : OcrBookText.markdown(paragraph);
            blocks.add(new Block(paragraph.box(), formatted, Kind.LINE));
            index = last;
        }
        return blocks;
    }

    /** Оценивает основной шрифт по высотам слов с весом, равным длине текста. */
    private float bodyHeight(OcrPage page) {
        List<Word> words = page.paragraphs().stream().flatMap(p -> p.words().stream())
                .sorted(Comparator.comparingDouble(word -> word.box().height())).toList();
        int middle = words.stream().mapToInt(word -> word.text().length()).sum() / 2;
        int weight = 0;
        for (Word word : words) {
            weight += word.text().length();
            if (weight >= middle) return Math.max(1, word.box().height());
        }
        return 10;
    }

    /** Не принимает длинный основной абзац за заголовок из-за отдельных высоких символов. */
    private int heading(Paragraph paragraph, String text, float body) {
        if (chapter(text)) return 1;
        if (text.length() > 180 || paragraph.height() < body * 1.3f) return 0;
        return 2;
    }

    /** Распознаёт самостоятельную метку главы, не выделяя каждое упоминание главы в тексте. */
    private boolean chapter(String text) { return text.matches("(?iu)^глава\\s+\\d+[.]?$"); }

    /** Соединяет только соседнее крупное название под меткой главы. */
    private boolean joins(Paragraph label, Paragraph title, float body) {
        return title.height() > body * 1.5f && title.box().top() >= label.box().top()
                && title.box().top() - label.box().bottom() < 80;
    }

    /** Исправляет дробление одного заголовка или незавершённого абзаца на соседние блоки OCR. */
    private int lastParagraph(List<Paragraph> values, int start, float body) {
        Paragraph first = values.get(start);
        if (chapter(OcrBookText.paragraph(first))) {
            return start + 1 < values.size() && joins(first, values.get(start + 1), body) ? start + 1 : start;
        }
        int level = heading(first, OcrBookText.paragraph(first), body);
        int last = start;
        while (last + 1 < values.size()) {
            Paragraph previous = values.get(last), next = values.get(last + 1);
            if (heading(next, OcrBookText.paragraph(next), body) != level || !near(previous, next, level > 0)) break;
            if (level == 0 && OcrBookText.paragraph(previous).matches("(?s).*[.!?:;…][\"”»)]?$")) break;
            last++;
        }
        return last;
    }

    /** Ограничивает объединение близкими строками одинакового размера, не переходя через изображения. */
    private boolean near(Paragraph previous, Paragraph next, boolean heading) {
        float gap = next.box().top() - previous.box().bottom();
        return gap >= -2 && gap <= Math.max(4, previous.height() * .9f)
                && Math.abs(previous.height() - next.height()) < previous.height() * .25f
                && Math.abs(previous.box().left() - next.box().left()) < (heading ? 12 : 50);
    }

    /** Объединяет строки без изменения распознанных слов и порядка их следования. */
    private Paragraph combined(List<Paragraph> values, int start, int last) {
        return new Paragraph(values.subList(start, last + 1).stream().flatMap(paragraph -> paragraph.lines().stream()).toList());
    }

    /** Экспортирует иллюстрации, не раздувая документ отдельными маленькими декоративными значками. */
    private void pictures(List<Block> blocks, int number, List<Box> regions, float width, float height) throws IOException {
        for (Box box : regions) {
            if (box.width() < width * .2f || box.height() < height * .06f || box.width() * box.height() < width * height * .025f) continue;
            String file = assets.image(number, box);
            if (file != null) blocks.add(new Block(box, "![Иллюстрация, страница " + number + "](" + file + ")", Kind.IMAGE));
        }
    }
}
