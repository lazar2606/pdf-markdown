package ru.javacraft.pdfmarkdown.render;

import ru.javacraft.pdfmarkdown.extraction.LineExtractor;
import java.util.List;
import java.util.Objects;
import static ru.javacraft.pdfmarkdown.model.Layout.*;

/** Формирует выделение и ссылки для одной строки без потери пробелов. */
final class InlineRenderer {
    private final StringBuilder output = new StringBuilder();
    private final StringBuilder run = new StringBuilder();
    private String lastStyle = "";
    private String lastUri;
    private Glyph previous;

    /** Создаёт независимое состояние форматирования одной строки. */
    private InlineRenderer() { }

    /** Преобразует строку в Markdown с необязательным выделением шрифта. */
    static String render(Line line, List<Link> links, boolean styles) {
        InlineRenderer renderer = new InlineRenderer();
        for (Glyph glyph : line.glyphs()) renderer.append(glyph, links, styles);
        renderer.flushRun();
        return renderer.output.toString().strip();
    }

    /** Продолжает текущий фрагмент или начинает фрагмент с другим оформлением. */
    private void append(Glyph glyph, List<Link> links, boolean styles) {
        String style = style(glyph, styles);
        String uri = uri(glyph, links);
        if (!style.equals(lastStyle) || !Objects.equals(uri, lastUri)) {
            flushRun();
            if (LineExtractor.needsSpace(previous, glyph)) output.append(' ');
        } else if (LineExtractor.needsSpace(previous, glyph)) run.append(' ');
        run.append(glyph.text());
        lastStyle = style;
        lastUri = uri;
        previous = glyph;
    }

    /** Возвращает Markdown-маркер начертания символа. */
    private String style(Glyph glyph, boolean enabled) {
        if (!enabled) return "";
        return glyph.bold() && glyph.italic() ? "***" : glyph.bold() ? "**" : glyph.italic() ? "*" : "";
    }

    /** Находит ссылку, содержащую центр символа. */
    private String uri(Glyph glyph, List<Link> links) {
        return links.stream().filter(link -> link.box().contains((glyph.box().left() + glyph.box().right()) / 2,
                (glyph.box().top() + glyph.box().bottom()) / 2)).map(Link::uri).findFirst().orElse(null);
    }

    /** Завершает фрагмент, оставляя внешние пробелы вне маркеров выделения. */
    private void flushRun() {
        String text = run.toString();
        run.setLength(0);
        if (text.isEmpty()) return;
        if (text.isBlank()) {
            output.append(text);
            return;
        }
        int leading = text.length() - text.stripLeading().length();
        int trailing = text.length() - text.stripTrailing().length();
        String content = lastStyle + Markdown.escape(text.strip()) + lastStyle;
        output.append(" ".repeat(leading));
        output.append(lastUri == null ? content : "[" + content + "](" + lastUri + ")");
        output.append(" ".repeat(trailing));
    }
}
