package ru.javacraft.pdfmarkdown.render;

import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.TextLine;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.Word;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static ru.javacraft.pdfmarkdown.model.Layout.*;

/** Сохраняет строки оглавления с номерами справа, не превращая их в случайные таблицы. */
final class OcrBookContents {
    /** Запрещает создание экземпляров преобразователя оглавления. */
    private OcrBookContents() { }

    /** Находит явно озаглавленное оглавление, не применяя правило к обычной книжной странице. */
    static boolean matches(OcrPage page) {
        return page.isContents();
    }

    /** Объединяет сегменты одной строки слева направо и сохраняет исходные номера страниц. */
    static List<Block> blocks(OcrPage page) {
        List<TextLine> lines = page.paragraphs().stream().flatMap(p -> p.lines().stream())
                .sorted(Comparator.comparingDouble(line -> line.box().bottom())).toList();
        List<Block> blocks = new ArrayList<>();
        List<Word> row = new ArrayList<>();
        float bottom = -100;
        for (TextLine line : lines) {
            if (!row.isEmpty() && Math.abs(line.box().bottom() - bottom) > Math.max(2, line.height() * .4f)) {
                append(blocks, row);
                row = new ArrayList<>();
            }
            row.addAll(line.words());
            bottom = line.box().bottom();
        }
        append(blocks, row);
        return blocks;
    }

    /** Записывает строку оглавления с одним пробелом между словами и общим заголовком страницы. */
    private static void append(List<Block> blocks, List<Word> words) {
        if (words.isEmpty()) return;
        TextLine line = new TextLine(words.stream().sorted(Comparator.comparingDouble(word -> word.box().left())).toList());
        String text = line.text();
        String prefix = text.matches("(?iu)^(оглавление|содержание)$") ? "# " : "";
        blocks.add(new Block(line.box(), prefix + Markdown.escape(text), Kind.LINE));
    }
}
