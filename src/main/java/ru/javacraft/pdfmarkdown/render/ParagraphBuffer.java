package ru.javacraft.pdfmarkdown.render;

/** Накапливает абзац или блок кода и безопасно завершает его в Markdown. */
final class ParagraphBuffer {
    private final StringBuilder output;
    private final StringBuilder text = new StringBuilder();
    private boolean code;

    /** Привязывает буфер абзаца к общему выводу страницы. */
    ParagraphBuffer(StringBuilder output) { this.output = output; }

    /** Возвращает признак текущего моноширинного блока. */
    boolean code() { return code; }

    /** Переключает режим следующего добавляемого текста. */
    void setCode(boolean value) { code = value; }

    /** Начинает пункт списка с уже рассчитанным отступом. */
    void startList(String value) { text.append(value); }

    /** Добавляет строку, объединяя переносы абзаца или сохраняя переносы кода. */
    void append(String value) {
        if (!text.isEmpty()) {
            if (code) text.append('\n');
            else if (text.charAt(text.length() - 1) == '\u00ad') text.setLength(text.length() - 1);
            else text.append(' ');
        }
        text.append(value);
    }

    /** Завершает непустой абзац и освобождает его буфер. */
    void flush() {
        if (text.isEmpty()) return;
        if (code) appendCode();
        else output.append(literalParagraph());
        output.append("\n\n");
        text.setLength(0);
    }

    /** Выбирает ограждение кода, не встречающееся внутри самого блока. */
    private void appendCode() {
        String fence = "```";
        while (text.indexOf(fence) >= 0) fence += "`";
        output.append(fence).append("\n").append(text).append("\n").append(fence);
    }

    /** Защищает обычный текст от случайного превращения в разметку списка или разделитель. */
    private String literalParagraph() {
        String value = text.toString();
        if (!DocumentStructure.isListText(value)) {
            value = value.replaceFirst("^(\\d+)\\. ", "$1\\\\. ").replaceFirst("^([-+=]{3,})$", "\\\\$1");
        }
        return value;
    }
}
