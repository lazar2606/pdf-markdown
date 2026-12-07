package ru.javacraft.pdfmarkdown;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.rendering.ImageType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

/** Проверяет четвёртую ориентацию и страницу, содержащую только таблицу без обычных абзацев. */
class UpsideDownTableOcrTest {
    @TempDir Path temp;

    /** Сохраняет таблицу после маскирования, даже когда общий OCR страницы больше не содержит слов. */
    @Test void restoresUpsideDownTableWithoutSurroundingText() throws Exception {
        Path input = input();
        var options = ConversionOptions.defaults().withOcr(OcrOptions.defaults().withEnabled(true));
        var result = new PdfMarkdownConverter().convert(input, temp.resolve("result"), options);
        String text = Files.readString(result.markdown());
        assertThat(result.tables()).isEqualTo(1);
        assertThat(text).contains("| Наименование | Количество | Цена | Сумма |", "| Бумага | 12 | 450,00 | 5400,00 |",
                "| Папки | 30 | 85,00 | 2550,00 |", "| Ручки | 24 | 60,00 | 1440,00 |", "| Итого | 66 |  | 9390,00 |");
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).containsExactly("OCR_APPLIED");
        assertThat(Files.readString(result.directory().resolve("conversion-report.json")))
                .contains("\"clockwiseRotationDegrees\" : 180");
        PdfAssertions.verifyAssets(result);
    }

    /** Создаёт PDF из повёрнутых пикселей без текстового слоя и метаданных поворота страницы. */
    private Path input() throws Exception {
        BufferedImage image = tableImage();
        Path path = temp.resolve("upside-down.pdf");
        try (var document = new PDDocument()) {
            var page = new PDPage(new PDRectangle(image.getWidth() * 72f / 250, image.getHeight() * 72f / 250));
            document.addPage(page);
            try (var stream = new PDPageContentStream(document, page)) {
                stream.drawImage(LosslessFactory.createFromImage(document, image), 0, 0,
                        page.getMediaBox().getWidth(), page.getMediaBox().getHeight());
            }
            document.save(path.toFile());
        } finally { image.flush(); }
        return path;
    }

    /** Берёт область таблицы с полями из независимого сохранённого скана и переворачивает на 180°. */
    private BufferedImage tableImage() throws Exception {
        try (var resource = getClass().getResourceAsStream("/pdf/russian-table-rotated-scan.pdf");
             var document = PDDocument.load(resource)) {
            BufferedImage page = new PDFRenderer(document).renderImageWithDPI(0, 250, ImageType.GRAY);
            int x = Math.round((document.getPage(0).getMediaBox().getWidth() / 2 - 255) * 250 / 72);
            int y = Math.round((document.getPage(0).getMediaBox().getHeight() / 2 - 135) * 250 / 72);
            int width = Math.round(510f * 250 / 72), height = Math.round(270f * 250 / 72);
            var result = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
            var graphics = result.createGraphics();
            graphics.translate(width, height);
            graphics.rotate(Math.PI);
            graphics.drawImage(page, 0, 0, width, height, x, y, x + width, y + height, null);
            graphics.dispose();
            page.flush();
            return result;
        }
    }
}
