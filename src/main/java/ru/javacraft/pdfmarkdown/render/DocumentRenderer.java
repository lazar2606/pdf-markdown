package ru.javacraft.pdfmarkdown.render;

import java.util.List;
import java.util.Map;
import static ru.javacraft.pdfmarkdown.model.Layout.*;

/** Состояние форматирования одной страницы: абзацы, заголовки и списки. */
public final class DocumentRenderer {
    private final DocumentStructure structure;
    private final List<Link> links;
    private final boolean inferHeadings;
    private final StringBuilder output = new StringBuilder();
    private final ParagraphBuffer paragraph = new ParagraphBuffer(output);
    private Line previous;
    private boolean previousList;
    private float listOrigin;
    private float listTextOrigin;

    /** Создаёт независимый форматировщик страницы с общими правилами документа. */
    public DocumentRenderer(DocumentStructure structure, List<Link> links) {
        this(structure, links, true);
    }

    /** Отключает вывод заголовков по шрифту, если OCR не определил начертание текста. */
    public DocumentRenderer(DocumentStructure structure, List<Link> links, boolean inferHeadings) {
        this.structure = structure;
        this.links = links;
        this.inferHeadings = inferHeadings;
    }

    /** Формирует Markdown в вычисленном порядке чтения блоков страницы. */
    public String render(List<Block> blocks, Map<Box, Line> lines) {
        for (Block block : ReadingOrder.order(blocks)) appendBlock(block, lines.get(block.box()));
        paragraph.flush();
        return output.toString();
    }

    /** Выбирает обработчик готового блока, заголовка, списка или обычной строки. */
    private void appendBlock(Block block, Line line) {
        if (block.kind() != Kind.LINE || line == null) {
            appendLiteral(block.markdown());
            return;
        }
        int heading = inferHeadings ? structure.headingLevel(line) : 0;
        if (heading > 0) appendHeading(line, heading);
        else if (DocumentStructure.isList(line)) appendList(line);
        else appendOrdinary(line);
    }

    /** Записывает готовую таблицу или изображение между абзацами. */
    private void appendLiteral(String markdown) {
        paragraph.flush();
        resetLineState();
        output.append(markdown).append("\n\n");
    }

    /** Записывает заголовок, не дублируя выделение шрифта маркерами Markdown. */
    private void appendHeading(Line line, int level) {
        paragraph.flush();
        resetLineState();
        output.append("#".repeat(level)).append(' ').append(InlineRenderer.render(line, links, false)).append("\n\n");
    }

    /** Начинает пункт списка и вычисляет его вложенность по отступу в PDF. */
    private void appendList(Line line) {
        paragraph.flush();
        paragraph.setCode(false);
        if (!previousList) listOrigin = line.box().left();
        listTextOrigin = listContentOrigin(line);
        int indent = Math.min(8, Math.max(0, Math.round((line.box().left() - listOrigin) / 18))) * 4;
        String value = InlineRenderer.render(line, links, true)
                .replaceFirst("^(\\*{1,3})(\\d{1,4}[.)])\\1\\s+", "$2 ")
                .replaceFirst("^[•●▪◦‣*+\\-]\\s+", "- ").replaceFirst("^(\\d+)\\)\\s+", "$1. ");
        paragraph.startList(" ".repeat(indent) + value);
        previousList = true;
        previous = line;
    }

    /** Запоминает отступ текста пункта, который может отличаться от отступа его номера. */
    private float listContentOrigin(Line line) {
        int marker = line.text().indexOf(' ');
        for (Glyph glyph : line.glyphs()) {
            if (marker <= 0 && !glyph.text().isBlank()) return glyph.box().left();
            marker -= glyph.text().length();
        }
        return line.box().left();
    }

    /** Объединяет строку с предыдущим абзацем либо начинает новый абзац. */
    private void appendOrdinary(Line line) {
        if (!continuesParagraph(line) || paragraph.code() != line.mono()) {
            paragraph.flush();
            previousList = false;
            paragraph.setCode(line.mono());
        }
        paragraph.append(paragraph.code() ? line.text() : InlineRenderer.render(line, links, true));
        previous = line;
    }

    /** Сравнивает интервалы, отступы и шрифты соседних строк абзаца. */
    private boolean continuesParagraph(Line line) {
        if (previous == null || Math.abs(line.size() - previous.size()) >= 1.5) return false;
        boolean atListText = previousList && Math.abs(line.box().left() - listTextOrigin) < line.size() * 2;
        return line.box().top() >= previous.box().top()
                && line.box().top() - previous.box().bottom() <= Math.max(5, line.size() * (atListText ? .95f : .65f))
                && (atListText || Math.abs(line.box().left() - previous.box().left()) < line.size() * 2);
    }

    /** Разрывает связь строк после заголовка или самостоятельного блока. */
    private void resetLineState() {
        paragraph.setCode(false);
        previousList = false;
        previous = null;
    }
}
