package ru.javacraft.pdfmarkdown.render;

import java.net.URI;
import java.util.List;

public final class Markdown {
    /** Запрещает создание экземпляров набора функций экранирования. */
    private Markdown() { }

    /** Экранирует текст PDF, не позволяя ему стать Markdown-разметкой или HTML. */
    public static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\\", "\\\\").replace("`", "\\`").replace("*", "\\*")
                .replace("_", "\\_").replace("[", "\\[").replace("]", "\\]")
                .replace("|", "\\|").replace("#", "\\#").replace("~", "\\~");
    }

    /** Экранирует ячейку таблицы, сохраняя переносы строк через br. */
    public static String cell(String text) {
        return escape(text.strip()).replace("\r\n", "<br>").replace("\n", "<br>").replace("\r", "<br>");
    }

    /** Возвращает безопасный адрес ссылки либо null для неподдерживаемой схемы. */
    public static String safeUri(String value) {
        try {
            URI uri = URI.create(value.strip());
            if (!List.of("https", "http", "mailto").contains(String.valueOf(uri.getScheme()).toLowerCase(java.util.Locale.ROOT))) return null;
            return uri.toASCIIString().replace("(", "%28").replace(")", "%29")
                    .replace("<", "%3C").replace(">", "%3E").replace("\"", "%22");
        } catch (IllegalArgumentException e) { return null; }
    }
}
