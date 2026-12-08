package ru.javacraft.pdfmarkdown.ocr;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class SparseTsvTest {
    /** Отмечает слабую страницу, даже если на ней нашлись отдельные уверенные слова. */
    @Test void distinguishesUnreliablePageFromEmptyPage() throws Exception {
        String header = TesseractTsvParser.HEADER;
        var weak = TesseractTsvParser.parseSparsePage(header + word("Hello", 90) + word("noise", 27) + word("echo", 40), 72);
        assertThat(weak.lowConfidence()).isTrue();
        assertThat(TesseractTsvParser.parseSparsePage(header, 72).lowConfidence()).isFalse();
    }

    /** Сохраняет надёжный текст и пропускает отдельные слабые слова на той же странице. */
    @Test void skipsNoiseOnReadablePage() throws Exception {
        String tsv = TesseractTsvParser.HEADER + word("Hello", 95) + word("world", 80) + word("noise", 20);
        var page = TesseractTsvParser.parseSparsePage(tsv, 72);
        assertThat(page.lowConfidence()).isFalse();
        assertThat(page.glyphs()).extracting(glyph -> glyph.text().strip()).containsExactly("Hello", "world");
    }

    /** Создаёт строку допустимого TSV для одного слова. */
    private String word(String text, int confidence) {
        return "5\t1\t1\t1\t1\t1\t100\t200\t40\t10\t" + confidence + "\t" + text + "\n";
    }
}
