package ru.javacraft.pdfmarkdown;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.javacraft.pdfmarkdown.model.Layout.Box;
import ru.javacraft.pdfmarkdown.model.Layout.Glyph;
import ru.javacraft.pdfmarkdown.ocr.OcrEngine;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

/** Проверяет сохранение таблицы при автоматическом форматировании структурированного OCR. */
class OcrTableConversionTest {
    @TempDir Path temp;

    /** Не подменяет настоящую таблицу абзацами при включении автоматического анализа. */
    @Test void retainsAlignedTableWithoutDocumentType() throws Exception {
        OcrPage page = table();
        var result = new PdfMarkdownConverter(engine(page)).convert(OcrFixtures.scan(temp.resolve("table.pdf")), temp.resolve("out"));
        assertThat(result.tables()).isEqualTo(1);
        assertThat(Files.readString(result.markdown())).contains("| Item | Qty | Price |", "| Alpha | 2 | 12.50 |",
                "| Gamma | 4 | 25.00 |", "assets/page-0001.jpg");
        PdfAssertions.verifyAssets(result);
    }

    /** Выравнивает колонки наклонённого скана и оставляет длинное описание в своей ячейке. */
    @Test void restoresSkewedTableFromSeparateOcrParagraphs() throws Exception {
        OcrPage page = skewedTable();
        var result = new PdfMarkdownConverter(engine(page)).convert(OcrFixtures.scan(temp.resolve("table.pdf")), temp.resolve("out"));
        assertThat(result.tables()).isEqualTo(1);
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).contains("TABLE_LAYOUT_REVIEW");
        assertThat(Files.readString(result.markdown())).contains("| Item | Qty | Price |",
                "| Whiteboard markers pack of 4 | 6 | $960.00 |", "| Postage | 3 |  |", "assets/page-0001.jpg");
    }

    /** Возвращает структурированный результат без зависимости от нативного OCR. */
    private OcrEngine engine(OcrPage page) {
        return new OcrEngine() {
            /** Возвращает слова детерминированной таблицы. */
            @Override public List<Glyph> recognize(Path path, OcrOptions options) { return page.glyphs(); }
            /** Передаёт также границы абзацев, как встроенный движок в автоматическом режиме. */
            @Override public OcrPage recognizePage(Path path, OcrOptions options) { return page; }
        };
    }

    /** Создаёт три устойчивые колонки, исключая зависимость структурного теста от качества OCR. */
    private OcrPage table() {
        var paragraphs = new ArrayList<OcrPage.Paragraph>();
        String[][] rows = {{"Item", "Qty", "Price"}, {"Alpha", "2", "12.50"},
                {"Beta", "3", "18.00"}, {"Gamma", "4", "25.00"}};
        for (int row = 0; row < rows.length; row++) {
            var words = new ArrayList<OcrPage.Word>();
            for (int column = 0; column < 3; column++) {
                float x = 50 + column * 120, y = 100 + row * 20;
                words.add(new OcrPage.Word(rows[row][column], new Box(x, y, x + 30, y + 10), 95));
            }
            paragraphs.add(new OcrPage.Paragraph(List.of(new OcrPage.TextLine(words))));
        }
        return new OcrPage(paragraphs.stream().flatMap(p -> p.words().stream()).map(OcrPage.Word::glyph).toList(), paragraphs, List.of());
    }

    /** Размещает подписи, числа и одну пустую ячейку как отдельные результаты OCR. */
    private OcrPage skewedTable() {
        var words = List.of(tilted("Item", 60, 100, 26), tilted("Qty", 345, 100, 22), tilted("Price", 430, 100, 31),
                tilted("Whiteboard", 60, 120, 71), tilted("markers", 140, 120, 60), tilted("pack", 237, 120, 25),
                tilted("of", 268, 120, 11), tilted("4", 283, 120, 6), tilted("6", 361, 120, 6), tilted("$960.00", 420, 120, 41),
                tilted("Paper", 60, 140, 32), tilted("3", 361, 140, 6), tilted("$12.30", 427, 140, 34),
                tilted("Pens", 60, 160, 30), tilted("11", 355, 160, 12), tilted("$248.20", 420, 160, 41),
                tilted("Postage", 60, 180, 39), tilted("3", 361, 180, 6), tilted("Closing note", 60, 215, 72));
        var paragraphs = words.stream().map(word -> new OcrPage.Paragraph(List.of(new OcrPage.TextLine(List.of(word))))).toList();
        return new OcrPage(words.stream().map(OcrPage.Word::glyph).toList(), paragraphs, List.of());
    }

    /** Сдвигает координаты слова пропорционально его положению по горизонтали. */
    private OcrPage.Word tilted(String text, float x, float y, float width) {
        float top = y + x * .027f;
        return new OcrPage.Word(text, new Box(x, top, x + width, top + 8), 95);
    }
}
