package ru.javacraft.pdfmarkdown;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

/** Проверяет предоставленный шумный скан без копирования пользовательского файла в Git. */
@EnabledIfSystemProperty(named = "pdf.ocr.sample", matches = ".+")
@DisabledIfSystemProperty(named = "pdf.ocr.integration.enabled", matches = "(?i)false")
class NoisyScanIntegrationTest {
    @TempDir Path temp;

    /** Проверяет заголовки, ключевые суммы и строки, пропадавшие при разметке единым блоком. */
    @Test void recognizesNoisyInvoiceAndMemo() throws Exception {
        var options = ConversionOptions.defaults().withOcr(OcrOptions.defaults().withEnabled(true));
        var result = new PdfMarkdownConverter().convert(Path.of(System.getProperty("pdf.ocr.sample")), temp.resolve("result"), options);
        String markdown = Files.readString(result.markdown());
        assertThat(result.pages()).isEqualTo(2);
        assertThat(markdown).contains("INVOICE", "47-2199-A", "$4.50", "$129.55", "$137.65", "Payment terms:",
                "MEMO", "Filing cabinet reorganization", "client surname", "green cabinets", "re-tabbed before the move",
                "Thank you for your cooperation");
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).containsExactly("OCR_APPLIED", "OCR_APPLIED");
        PdfAssertions.verifyAssets(result);
        verifyAutomaticSettings(result);
    }

    /** Подтверждает самостоятельный выбор языка, разрешения и фильтра для обеих страниц. */
    private void verifyAutomaticSettings(ConversionResult result) throws Exception {
        var report = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(result.directory().resolve("conversion-report.json").toFile());
        assertThat(report.get("ocr").get("automatic").asBoolean()).isTrue();
        assertThat(report.get("ocrPages").size()).isEqualTo(2);
        for (var page : report.get("ocrPages")) {
            assertThat(page.get("selection").asText()).isEqualTo("automatic");
            var settings = page.get("settings");
            assertThat(settings.get("languages").asText()).isEqualTo("eng");
            assertThat(settings.get("dpi").asInt()).isEqualTo(200);
            assertThat(settings.get("pageSegMode").asInt()).isEqualTo(11);
            assertThat(settings.get("denoise").asBoolean()).isTrue();
        }
    }
}
