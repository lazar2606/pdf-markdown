package ru.javacraft.pdfmarkdown.ocr.layout;

import org.junit.jupiter.api.Test;
import ru.javacraft.pdfmarkdown.ConversionException;
import ru.javacraft.pdfmarkdown.model.Layout.Box;
import ru.javacraft.pdfmarkdown.ocr.TesseractTsvParser;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

/** Проверяет сохранение абзацев и исключение графики без загрузки нативного OCR. */
class OcrBookParserTest {
    /** Сохраняет числовую колонку из отдельного абзаца, если значения уверенно распознаны. */
    @Test void preservesStandaloneNumericColumn() throws Exception {
        String tsv = TesseractTsvParser.HEADER + "1\t1\t0\t0\t0\t0\t0\t0\t600\t800\t-1\t\n"
                + word(1, 1, 500, 300, "$960.00", 95) + word(1, 2, 500, 320, "₹1,745.00", 90)
                + word(1, 3, 500, 340, "41,280", 95) + word(2, 1, 500, 400, "?*", 95)
                + word(3, 1, 500, 420, "2,420", 15);
        var result = OcrBookParser.parse(tsv, 72, new OcrRegions(List.of(), List.of()));
        assertThat(result.glyphs()).extracting(glyph -> glyph.text().strip()).containsExactly("$960.00", "₹1,745.00", "41,280");
    }

    /** Не теряет десятичные суммы и длинные числовые значения в отдельных абзацах таблицы. */
    @Test void preservesDecimalAndMarginalNumbersInsideTableRegion() throws Exception {
        String tsv = TesseractTsvParser.HEADER + "1\t1\t0\t0\t0\t0\t0\t0\t600\t800\t-1\t\n"
                + word(1, 1, 10, 20, "12", 95) + word(2, 1, 10, 760, "9390,00", 95)
                + word(3, 1, 100, 400, "1234567.89", 95);
        var result = OcrBookParser.parse(tsv, 72, new OcrRegions(List.of(), List.of()), true);
        assertThat(result.glyphs()).extracting(glyph -> glyph.text().strip()).containsExactly("12", "9390,00", "1234567.89");
    }

    /** Сохраняет номер главы, убирая краевой номер страницы и текст внутри фотографии. */
    @Test void preservesParagraphsAndRejectsPictureTextAndPageNumbers() throws Exception {
        String tsv = TesseractTsvParser.HEADER + "1\t1\t0\t0\t0\t0\t0\t0\t600\t800\t-1\t\n"
                + word(1, 1, 100, 50, "Глава", 95) + word(1, 1, 165, 50, "2", 95)
                + word(2, 1, 100, 300, "Первая", 95) + word(2, 2, 100, 320, "Вторая", 95)
                + word(3, 1, 100, 180, "Фотошум", 95) + word(4, 1, 25, 50, "34", 95)
                + word(5, 1, 100, 500, "мусор", 10) + word(6, 1, 500, 400, "17", 95);
        var picture = new Box(80, 150, 400, 250);
        var result = OcrBookParser.parse(tsv, 72, new OcrRegions(List.of(picture), List.of(picture)));
        assertThat(result.paragraphs()).hasSize(3);
        assertThat(result.paragraphs().get(0).lines().get(0).text()).isEqualTo("Глава 2");
        assertThat(result.paragraphs().get(1).lines()).hasSize(2);
        assertThat(result.glyphs()).extracting(glyph -> glyph.text().strip())
                .contains("17").doesNotContain("Фотошум", "34", "мусор");
    }

    /** Отбрасывает недостоверное поле confidence вместо молчаливого сохранения испорченного протокола. */
    @Test void rejectsInvalidConfidence() {
        String tsv = TesseractTsvParser.HEADER + word(1, 1, 100, 300, "Слово", 95).replace("95\t", "NaN\t");
        assertThatThrownBy(() -> OcrBookParser.parse(tsv, 72, new OcrRegions(List.of(), List.of())))
                .isInstanceOf(ConversionException.class);
    }

    /** Формирует слово TSV с различимыми координатами и идентификаторами строки и абзаца. */
    private String word(int paragraph, int line, int x, int y, String text, int confidence) {
        return "5\t1\t1\t" + paragraph + "\t" + line + "\t1\t" + x + "\t" + y + "\t50\t20\t" + confidence + "\t" + text + "\n";
    }
}
