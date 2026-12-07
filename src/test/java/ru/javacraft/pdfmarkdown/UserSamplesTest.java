package ru.javacraft.pdfmarkdown;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

/** Opt-in: user-owned PDFs are never copied into source control. */
@EnabledIfSystemProperty(named = "pdf.samples", matches = ".+")
class UserSamplesTest {
    @TempDir Path temp;

    /** Проверяет обе таблицы и их крайние строки в пользовательском примере. */
    @Test void convertsTableSample() throws Exception {
        var result = convert("sample-table.pdf", "tables");
        assertThat(result.pages()).isEqualTo(1);
        assertThat(result.tables()).isEqualTo(2);
        assertThat(result.images()).isZero();
        assertThat(Files.readString(result.markdown())).contains("# Sample PDF with Tables", "## Monthly Report",
                "| ID | Name | Category | Value | Status |", "| 10 | Kappa | Type C | $175.00 | Pending |", "| Jun | $10,000 | $7,500 | $2,500 |");
    }

    /** Проверяет экспорт всех 36 изображений из 18-страничного примера. */
    @Test void convertsImageSample() throws Exception {
        var result = convert("sample-heavy.pdf", "heavy");
        assertThat(result.pages()).isEqualTo(18);
        assertThat(result.images()).isEqualTo(36);
        assertThat(result.tables()).isZero();
        assertThat(result.warnings()).isEmpty();
        PdfAssertions.verifyAssets(result);
    }

    /** Проверяет сохранение всех абзацев и последнего заголовка текстового примера. */
    @Test void convertsTextSample() throws Exception {
        var result = convert("sample10.pdf", "text");
        assertThat(result.pages()).isEqualTo(10);
        assertThat(result.tables()).isZero();
        assertThat(result.images()).isZero();
        String markdown = Files.readString(result.markdown());
        assertThat(markdown).contains("# Page 1 of 10", "# Page 10 of 10", "page-10", "et dolore magna aliqua.");
        assertThat(markdown.split("Lorem ipsum", -1).length - 1).isEqualTo(60);
    }

    /** Конвертирует пример из явно переданной папки в отдельный тестовый каталог. */
    private ConversionResult convert(String input, String output) throws Exception {
        Path samples = Path.of(System.getProperty("pdf.samples"));
        return new PdfMarkdownConverter().convert(samples.resolve(input), temp.resolve(output));
    }
}
