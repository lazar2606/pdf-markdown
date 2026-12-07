package ru.javacraft.pdfmarkdown.render;

import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.Paragraph;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.TextLine;
import java.util.Set;

/** Собирает строки одного книжного абзаца без произвольных разрывов и OCR-геометрических эвристик. */
final class OcrBookText {
    private static final Set<String> SUFFIXES = Set.of("то", "либо", "нибудь", "таки", "ка");
    private static final Set<String> PREFIXES = Set.of("интернет", "бизнес", "веб", "онлайн", "санкт", "нью", "темно", "светло");

    /** Запрещает создание экземпляров сборщика текста. */
    private OcrBookText() { }

    /** Соединяет только строки одного распознанного абзаца, сохраняя отдельные абзацы. */
    static String paragraph(Paragraph paragraph) {
        StringBuilder text = new StringBuilder();
        for (TextLine line : paragraph.lines()) append(text, line.text());
        return text.toString();
    }

    /** Сохраняет отдельные строки формы, когда подписи и значения разделены большими пробелами. */
    static String markdown(Paragraph paragraph) {
        long fields = paragraph.lines().stream().filter(OcrBookText::field).count();
        if (fields < 3) return Markdown.escape(paragraph(paragraph));
        return String.join("  \n", paragraph.lines().stream().map(line -> Markdown.escape(line.text())).toList());
    }

    /** Отличает широкое поле ввода от обычного межсловного пробела в книжном абзаце. */
    private static boolean field(TextLine line) {
        for (int index = 1; index < line.words().size(); index++) {
            float gap = line.words().get(index).box().left() - line.words().get(index - 1).box().right();
            if (gap > Math.max(25, line.height() * 4)) return true;
        }
        return false;
    }

    /** Соединяет обычный перенос со строчной буквой и сохраняет распространённые составные слова. */
    private static void append(StringBuilder text, String line) {
        if (!text.isEmpty()) {
            if (text.charAt(text.length() - 1) == '\u00ad') text.setLength(text.length() - 1);
            else if (wrapped(text.toString(), line)) {
                if (hyphenated(text.toString(), line)) text.setLength(text.length() - 1);
            }
            else text.append(' ');
        }
        text.append(line);
    }

    /** Сохраняет дефис составного слова без пробела на границе строк. */
    private static boolean wrapped(String previous, String next) {
        return previous.matches("(?s).*[\\p{L}]-$") && !next.isEmpty() && Character.isLowerCase(next.codePointAt(0));
    }

    /** Ограничивает соединение дефиса русскими словами и известными исключениями. */
    private static boolean hyphenated(String previous, String next) {
        if (!previous.matches("(?s).*[А-Яа-яЁё]{3,}-$") || !next.matches("[а-яё]{2,}.*")) return false;
        String prefix = previous.replaceFirst("(?s).*?([А-Яа-яЁё]+)-$", "$1").toLowerCase(java.util.Locale.ROOT);
        String suffix = next.replaceFirst("^([а-яё]+).*", "$1");
        return !PREFIXES.contains(prefix) && !SUFFIXES.contains(suffix);
    }
}
