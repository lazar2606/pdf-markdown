package ru.javacraft.pdfmarkdown;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

/** Проверяет реальную форму по явно переданному пути, не добавляя персональный документ в репозиторий. */
@EnabledIfSystemProperty(named = "pdf.ocr.employment", matches = ".+")
@DisabledIfSystemProperty(named = "pdf.ocr.integration.enabled", matches = "(?i)false")
class EmploymentScanIntegrationTest {
    @TempDir Path temp;

    /** Проверяет две таблицы, порядок заголовков и автоматическую коррекцию страниц. */
    @Test void restoresSidewaysFormAndItsTenColumns() throws Exception {
        var result = new PdfMarkdownConverter().convert(Path.of(System.getProperty("pdf.ocr.employment")), temp.resolve("result"));
        String markdown = Files.readString(result.markdown());
        assertThat(result.tables()).isEqualTo(2);
        assertThat(markdown).contains("Форма СТД-Р", "30.07.2018", "01.09.2020", "01.09.2022", "31.01.2023", "Приказ");
        assertThat(markdown.indexOf("Сведения о работнике")).isLessThan(markdown.indexOf("| ---"));
        assertThat(markdown.lines().filter(line -> line.startsWith("| ---"))).hasSize(2);
        var report = new ObjectMapper().readTree(result.directory().resolve("conversion-report.json").toFile());
        for (var page : report.get("ocrPages")) {
            assertThat(page.get("pageRotationDegrees").asInt()).isEqualTo(270);
            assertThat(page.get("tables").get(0).get("columns").asInt()).isEqualTo(10);
        }
        PdfAssertions.verifyAssets(result);
    }
}
