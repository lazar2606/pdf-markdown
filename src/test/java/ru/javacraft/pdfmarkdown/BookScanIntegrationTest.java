package ru.javacraft.pdfmarkdown;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

/** Проверяет характерные страницы предоставленной книги без её добавления в репозиторий. */
@EnabledIfSystemProperty(named = "pdf.ocr.book", matches = ".+")
@DisabledIfSystemProperty(named = "pdf.ocr.integration.enabled", matches = "(?i)false")
class BookScanIntegrationTest {
    @TempDir Path temp;

    /** Проверяет заголовки, фотографии, английские названия и отсутствие таблиц вместо оглавления. */
    @Test void restoresBookLayout() throws Exception {
        Path input = selectedPages();
        var options = ConversionOptions.defaults().withOcr(OcrOptions.defaults().withEnabled(true));
        var result = new PdfMarkdownConverter().convert(input, temp.resolve("result"), options);
        String markdown = Files.readString(result.markdown());
        assertThat(result.pages()).isEqualTo(6);
        assertThat(result.tables()).isZero();
        assertThat(markdown).contains("# Оглавление", "# Глава 2. Профессиональная работа в студии",
                "## Имитация эффекта применения кольцевой вспышки", "Ray Flash", "Lens Corrections", "Photoshop Lightroom");
        assertThat(markdown).contains("часть 2 17", "Правда об объективах 73");
        assertThat(markdown).doesNotContain("| --- |");
        assertThat(markdown.lines().filter(line -> line.startsWith("![Иллюстрация")).count()).isGreaterThanOrEqualTo(4);
        PdfAssertions.verifyAssets(result);
        verifyAutomaticSettings(result);
    }

    /** Проверяет реальный автоматический выбор, а не только совпадение отдельных распознанных слов. */
    private void verifyAutomaticSettings(ConversionResult result) throws Exception {
        var report = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(result.directory().resolve("conversion-report.json").toFile());
        assertThat(report.get("ocr").get("automatic").asBoolean()).isTrue();
        assertThat(report.get("ocrPages").size()).isEqualTo(6);
        for (var page : report.get("ocrPages")) {
            assertThat(page.get("selection").asText()).isEqualTo("automatic");
            var settings = page.get("settings");
            assertThat(settings.get("dpi").asInt()).isEqualTo(250);
            assertThat(settings.get("pageSegMode").asInt()).isEqualTo(3);
            assertThat(settings.get("denoise").asBoolean()).isFalse();
        }
    }

    /** Копирует только оглавление, открытие главы и страницы с крупными иллюстрациями во временную фикстуру. */
    private Path selectedPages() throws Exception {
        Path input = temp.resolve("book-sample.pdf");
        try (var source = PDDocument.load(Path.of(System.getProperty("pdf.ocr.book")).toFile());
             var selected = new PDDocument()) {
            for (int page : new int[]{6, 35, 50, 90, 150, 220}) selected.importPage(source.getPage(page - 1));
            selected.save(input.toFile());
        }
        return input;
    }
}
