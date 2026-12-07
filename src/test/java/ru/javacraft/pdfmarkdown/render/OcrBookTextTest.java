package ru.javacraft.pdfmarkdown.render;

import org.junit.jupiter.api.Test;
import ru.javacraft.pdfmarkdown.model.Layout.Box;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.*;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

/** Проверяет соединение книжных строк без глобального удаления дефисов из текста. */
class OcrBookTextTest {
    /** Соединяет обычный перенос, сохраняя распространённые составные слова и частицы. */
    @Test void joinsWrappedWordsAndPreservesCompoundWords() {
        assertThat(text("широко-", "угольный объектив")).isEqualTo("широкоугольный объектив");
        assertThat(text("когда-", "нибудь")).isEqualTo("когда-нибудь");
        assertThat(text("интернет-", "магазин")).isEqualTo("интернет-магазин");
        assertThat(text("wide-", "angle lens")).isEqualTo("wide-angle lens");
        assertThat(text("строка", "продолжение")).isEqualTo("строка продолжение");
    }

    /** Сохраняет поля формы отдельными строками вместо склеивания в книжный абзац. */
    @Test void preservesFormFieldLines() {
        var lines = java.util.stream.IntStream.range(0, 3).mapToObj(index -> new TextLine(List.of(
                new Word("Поле " + index, new Box(10, index * 20, 50, index * 20 + 10), 95),
                new Word("Значение", new Box(150, index * 20, 220, index * 20 + 10), 95)))).toList();
        assertThat(OcrBookText.markdown(new Paragraph(lines)))
                .isEqualTo("Поле 0 Значение  \nПоле 1 Значение  \nПоле 2 Значение");
        var paragraph = new Paragraph(List.of(new TextLine(List.of(new Word("Простой абзац", new Box(0, 0, 100, 10), 90)))));
        assertThat(OcrBookText.markdown(paragraph)).isEqualTo("Простой абзац");
    }

    /** Создаёт две строки одного абзаца с заданным текстом. */
    private String text(String first, String second) {
        var box = new Box(10, 10, 100, 20);
        var lines = List.of(new TextLine(List.of(new Word(first, box, 95))),
                new TextLine(List.of(new Word(second, box, 95))));
        return OcrBookText.paragraph(new Paragraph(lines));
    }
}
