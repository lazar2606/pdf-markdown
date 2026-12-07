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
        var engine = new OcrEngine() {
            /** Возвращает слова детерминированной таблицы. */
            @Override public List<Glyph> recognize(Path path, OcrOptions options) { return page.glyphs(); }
            /** Передаёт также границы абзацев, как встроенный движок в автоматическом режиме. */
            @Override public OcrPage recognizePage(Path path, OcrOptions options) { return page; }
        };
        var options = ConversionOptions.defaults().withOcr(OcrOptions.defaults().withEnabled(true));
        var result = new PdfMarkdownConverter(engine).convert(OcrFixtures.scan(temp.resolve("table.pdf")), temp.resolve("out"), options);
        assertThat(result.tables()).isEqualTo(1);
        assertThat(Files.readString(result.markdown())).contains("| Item | Qty | Price |", "| Alpha | 2 | 12.50 |",
                "| Gamma | 4 | 25.00 |", "assets/page-0001.jpg");
        PdfAssertions.verifyAssets(result);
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
}
