package ru.javacraft.pdfmarkdown;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.javacraft.pdfmarkdown.extraction.LineExtractor;
import ru.javacraft.pdfmarkdown.ocr.TesseractTsvParser;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.*;

class TesseractTsvParserTest {
    @TempDir Path temp;

    /** Проверяет UTF-8-слова, PDF-координаты и выравнивание по общей базовой линии. */
    @Test void parsesWordsAndCoordinates() throws Exception {
        var glyphs = TesseractTsvParser.parse(OcrFixtures.tsv(), 300);
        assertThat(glyphs).hasSize(2);
        assertThat(LineExtractor.lines(glyphs)).singleElement().extracting(line -> line.text()).isEqualTo("Hello мир");
        assertThat(glyphs.get(0).box().left()).isEqualTo(48);
        assertThat(glyphs.get(0).box().bottom()).isEqualTo(glyphs.get(1).box().bottom());
    }

    /** Не склеивает отдельные слова OCR даже при почти соприкасающихся прямоугольниках. */
    @Test void preservesRecognizedWordBoundaries() throws Exception {
        String tsv = OcrFixtures.tsv().replace("\t400\t200\t200\t80", "\t361\t200\t200\t80");
        var lines = LineExtractor.lines(TesseractTsvParser.parse(tsv, 300));
        assertThat(lines).singleElement().extracting(line -> line.text()).isEqualTo("Hello мир");
    }

    /** Проверяет, что повреждённый TSV не становится тихо пустым результатом OCR. */
    @Test void rejectsInvalidTsv() throws Exception {
        Path file = Files.writeString(temp.resolve("invalid.tsv"), "not TSV");
        assertThatThrownBy(() -> TesseractTsvParser.parse(file, 300)).isInstanceOf(ConversionException.class);
        Files.writeString(file, OcrFixtures.tsv().replace("200\t210", "NaN\t210"));
        assertThatThrownBy(() -> TesseractTsvParser.parse(file, 300)).isInstanceOf(ConversionException.class);
    }
}
