package ru.javacraft.pdfmarkdown;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

/** Проверяет ориентацию целой растровой страницы независимо от поворотов отдельных таблиц. */
@DisabledIfSystemProperty(named = "pdf.ocr.integration.enabled", matches = "(?i)false")
class ScannedPageOrientationTest {
    @TempDir Path temp;

    /** Восстанавливает обе боковые ориентации без ручных параметров, сохраняя исходный PDF. */
    @Test void restoresSidewaysPagesBeforeTextAndTableRecognition() throws Exception {
        Path input = input();
        byte[] original = Files.readAllBytes(input);
        var result = new PdfMarkdownConverter().convert(input, temp.resolve("result"));
        assertThat(result.tables()).isEqualTo(2);
        var report = new ObjectMapper().readTree(result.directory().resolve("conversion-report.json").toFile());
        String markdown = Files.readString(result.markdown());
        for (int index = 0; index < 2; index++) {
            assertThat(report.get("ocrPages").get(index).get("pageRotationDegrees").asInt()).isEqualTo(index == 0 ? 270 : 90);
            String page = markdown.split("<!-- Page " + (index + 1) + " -->")[1].split("<a id=")[0];
            assertThat(page).contains("Ведомость выдачи материалов", "Документ проверен",
                    "| Наименование | Количество | Цена | Сумма |", "| Бумага | 12 | 450,00 | 5400,00 |");
            assertThat(page.indexOf("Ведомость")).isLessThan(page.indexOf("| Наименование"));
        }
        assertThat(Files.readAllBytes(input)).isEqualTo(original);
        PdfAssertions.verifyAssets(result);
    }

    /** Создаёт только растровые страницы с нулевым поворотом PDF и боковыми пикселями. */
    private Path input() throws Exception {
        Path input = temp.resolve("sideways.pdf");
        try (var resource = getClass().getResourceAsStream("/pdf/russian-table-rotated-scan.pdf");
             var fixture = PDDocument.load(resource); var output = new PDDocument()) {
            BufferedImage source = new PDFRenderer(fixture).renderImageWithDPI(0, 200, ImageType.GRAY);
            try { append(output, source, true); append(output, source, false); }
            finally { source.flush(); }
            assertThat(new PDFTextStripper().getText(output)).isBlank();
            for (var page : output.getPages()) assertThat(page.getRotation()).isZero();
            output.save(input.toFile());
        }
        return input;
    }

    /** Встраивает точный поворот пикселей, не добавляя текстовый слой и метаданные ориентации. */
    private void append(PDDocument output, BufferedImage source, boolean clockwise) throws Exception {
        var image = new BufferedImage(source.getHeight(), source.getWidth(), BufferedImage.TYPE_BYTE_GRAY);
        var graphics = image.createGraphics();
        if (clockwise) { graphics.translate(source.getHeight(), 0); graphics.rotate(Math.PI / 2); }
        else { graphics.translate(0, source.getWidth()); graphics.rotate(-Math.PI / 2); }
        graphics.drawImage(source, 0, 0, null);
        graphics.dispose();
        var page = new PDPage(new PDRectangle(image.getWidth() * 72f / 200, image.getHeight() * 72f / 200));
        output.addPage(page);
        try (var stream = new PDPageContentStream(output, page)) {
            stream.drawImage(LosslessFactory.createFromImage(output, image), 0, 0,
                    page.getMediaBox().getWidth(), page.getMediaBox().getHeight());
        } finally { image.flush(); }
    }
}
