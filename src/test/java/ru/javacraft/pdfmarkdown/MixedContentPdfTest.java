package ru.javacraft.pdfmarkdown;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Регрессия на документе с цифровым текстом, таблицей, иллюстрациями и добавленным сканом. */
@DisabledIfSystemProperty(named = "pdf.mixed.enabled", matches = "(?i)false")
class MixedContentPdfTest {
    private static final String SHA256 = "47c1d49218f0ce8f4c93730ab38402432cb15d91cb30363dbae5772010a1e2d3";
    @TempDir Path temp;

    /** Проверяет один смешанный документ с настоящим OCR и с явно выключенным распознаванием. */
    @ParameterizedTest(name = "Mixed PDF with OCR={0}")
    @ValueSource(booleans = {false, true})
    void convertsPublicMixedContentDocument(boolean ocr) throws Exception {
        assumeFalse(ocr && "false".equalsIgnoreCase(System.getProperty("pdf.ocr.integration.enabled")));
        Path input = copyFixture();
        var options = ConversionOptions.defaults().withOcr(OcrOptions.defaults().withEnabled(ocr));
        var result = new PdfMarkdownConverter().convert(input, temp.resolve("converted"), options);
        assertThat(result.pages()).isEqualTo(9);
        assertThat(result.tables()).isEqualTo(1);
        assertThat(result.images()).isGreaterThanOrEqualTo(4);
        String markdown = Files.readString(result.markdown());
        verifyText(markdown);
        verifyTable(markdown);
        verifyOrder(markdown, ocr);
        PdfAssertions.verifyAssets(result);
        verifyImages(result.directory());
        verifyScan(markdown, ocr);
        verifyWarnings(result, ocr);
    }

    /** Копирует готовый PDF со сканом, проверяя контрольную сумму и отсутствие текстового слоя скана. */
    private Path copyFixture() throws Exception {
        try (var resource = getClass().getResourceAsStream("/pdf/mixed-business-document-with-scan.pdf")) {
            assertThat(resource).as("Bundled mixed PDF with a scanned page").isNotNull();
            byte[] content = resource.readAllBytes();
            String checksum = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
            assertThat(checksum).isEqualTo(SHA256);
            Path input = Files.write(temp.resolve("source.pdf"), content);
            verifyScanPage(input);
            return input;
        }
    }

    /** Подтверждает, что сохранённый PDF содержит девять страниц, а у скана нет текстового слоя. */
    private void verifyScanPage(Path input) throws Exception {
        try (var document = PDDocument.load(input.toFile())) {
            assertThat(document.getNumberOfPages()).isEqualTo(9);
            var text = new PDFTextStripper();
            text.setStartPage(9);
            text.setEndPage(9);
            assertThat(text.getText(document)).isBlank();
        }
    }

    /** Проверяет заголовки, списки, объединение строк абзаца и символы вне ASCII. */
    private void verifyText(String markdown) {
        assertThat(markdown).contains("# Sample Business Document", "# 1. Section 1", "# 5. Section 5",
                "- Realistic structure: headings, lists, tables, and images",
                "It exists so that developers, QA testers, and product teams",
                "café, naïve, and Zürich", "currency symbols (€, £, ¥)");
        assertThat(markdown.split("<a id=\"page-", -1)).hasSize(10);
    }

    /** Проверяет порядок колонок и содержимое первой и последней строк исходной таблицы. */
    private void verifyTable(String markdown) {
        assertThat(markdown).contains("| Order ID | Date | Customer | Region | Product | Category | Qty | Total |",
                "| PB-100001 | 2025-10-06 | Harbourfront Textiles | Illinois | Warehouse Scanner | Hardware | 10 | $3,200.00 |",
                "| PB-100008 | 2025-01-19 | Harbourfront Textiles | Manitoba | Training Seat | Services | 2 | $550.00 |");
        assertThat(markdown.split("\\| PB-10000", -1)).hasSize(9);
    }

    /** Проверяет, что таблица и изображение остались между соответствующими разделами. */
    private void verifyOrder(String markdown, boolean ocr) {
        String picture = "(assets/page-0002." + (ocr ? "jpg" : "png") + ")";
        assertThat(markdown.indexOf("# 1. Section 1")).isLessThan(markdown.indexOf("| Order ID |"));
        assertThat(markdown).contains(picture);
        assertThat(markdown.indexOf("| PB-100008 |")).isLessThan(markdown.indexOf(picture));
        assertThat(markdown.indexOf(picture)).isLessThan(markdown.indexOf("# 2. Section 2"));
    }

    /** Проверяет читаемость PNG-иллюстраций и JPEG-снимков автоматически обработанных страниц. */
    private void verifyImages(Path directory) throws Exception {
        try (var paths = Files.list(directory.resolve("assets"))) {
            var images = paths.toList();
            assertThat(images).hasSizeGreaterThanOrEqualTo(4);
            for (Path image : images) {
                assertThat(image.getFileName().toString()).matches(".*\\.(png|jpg)");
                var decoded = ImageIO.read(image.toFile());
                assertThat(decoded).isNotNull();
                assertThat(decoded.getWidth()).isGreaterThan(100);
                assertThat(decoded.getHeight()).isGreaterThan(100);
                decoded.flush();
            }
        }
    }

    /** Проверяет распознавание скана, его порядок в Markdown и сохранение исходного изображения. */
    private void verifyScan(String markdown, boolean ocr) {
        String scan = markdown.substring(markdown.indexOf("<a id=\"page-9\"></a>"));
        assertThat(markdown.indexOf("# 5. Section 5")).isLessThan(markdown.indexOf("<a id=\"page-9\"></a>"));
        assertThat(scan).contains("(assets/page-0009." + (ocr ? "jpg" : "png") + ")");
        if (ocr) {
            assertThat(scan).contains("OCR invoice", "Customer Alpha", "Total 125.50", "Привет мир",
                    "[Исходный скан страницы 9]");
        } else {
            assertThat(scan).contains("![Страница 9]");
            assertThat(markdown).doesNotContain("OCR invoice", "Customer Alpha", "Привет мир");
        }
    }

    /** Проверяет OCR именно на скане, сохраняя цифровые страницы без OCR-предупреждений. */
    private void verifyWarnings(ConversionResult result, boolean ocr) {
        assertThat(result.warnings()).extracting(ConversionResult.Warning::page).containsOnly(2, 5, 8, 9);
        assertThat(result.warnings()).filteredOn(warning -> warning.page() == 9)
                .extracting(ConversionResult.Warning::code).containsExactly(ocr ? "OCR_APPLIED" : "NO_TEXT_LAYER");
        if (ocr) {
            assertThat(result.warnings()).extracting(ConversionResult.Warning::code)
                    .isSubsetOf("OCR_APPLIED", "OCR_EMPTY", "NO_TEXT_LAYER");
        } else {
            assertThat(result.warnings()).extracting(ConversionResult.Warning::code).containsOnly("NO_TEXT_LAYER");
        }
    }
}
