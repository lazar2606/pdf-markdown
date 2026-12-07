package ru.javacraft.pdfmarkdown.ocr;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

/** Проверяет автоматический выбор по пикселям и геометрии без загрузки нативного OCR. */
class AutomaticOcrTest {
    @TempDir Path temp;

    /** Отличает отдельные точки от тонких непрерывных линий, не требуя признака книги. */
    @Test void selectsDifferentProcessingForCleanAndNoisyPages() throws Exception {
        var image = image();
        Path clean = temp.resolve("clean.png"), noisy = temp.resolve("noisy.png");
        ImageIO.write(image, "png", clean.toFile());
        for (int y = 5; y < 195; y += 11) for (int x = 5; x < 195; x += 11) image.setRGB(x, y, Color.BLACK.getRGB());
        ImageIO.write(image, "png", noisy.toFile());
        var original = OcrOptions.defaults().withEnabled(true);
        var cleanOptions = AutomaticOcr.select(clean, original, 250);
        var noisyOptions = AutomaticOcr.select(noisy, original, 200);
        assertThat(cleanOptions.bookLayout()).isTrue();
        assertThat(cleanOptions.denoise()).isFalse();
        assertThat(noisyOptions.pageSegMode()).isEqualTo(11);
        assertThat(noisyOptions.denoise()).isTrue();
        assertThat(original.automatic()).isTrue();
        image.flush();
    }

    /** Сохраняет изображения с плотной фактурой, не принимая каждую мелкую деталь фотографии за шум. */
    @Test void doesNotDenoiseDensePicture() {
        var image = image();
        for (int y = 0; y < 200; y++) for (int x = 0; x < 200; x += 2) image.setRGB(x, y, Color.BLACK.getRGB());
        assertThat(ScanNoise.detected(image)).isFalse();
        image.flush();
    }

    /** Учитывает размер исходного скана независимо от поворота страницы и игнорирует маленькие иллюстрации. */
    @Test void derivesDpiFromPaintedScan() throws Exception {
        try (var document = new PDDocument()) {
            var page = new PDPage(PDRectangle.LETTER);
            page.setRotation(90);
            document.addPage(page);
            var image = new BufferedImage(1700, 2200, BufferedImage.TYPE_BYTE_GRAY);
            var raster = LosslessFactory.createFromImage(document, image);
            try (var stream = new PDPageContentStream(document, page)) { stream.drawImage(raster, 0, 0, 612, 792); }
            assertThat(AutomaticOcr.dpi(page)).isEqualTo(200);
            var small = new PDPage(PDRectangle.LETTER);
            document.addPage(small);
            try (var stream = new PDPageContentStream(document, small)) { stream.drawImage(raster, 0, 0, 60, 80); }
            assertThat(AutomaticOcr.dpi(small)).isEqualTo(300);
            image.flush();
        }
    }

    /** Рисует тонкие штрихи на светлом фоне для защиты от ошибочного шумоподавления. */
    private BufferedImage image() {
        var image = new BufferedImage(200, 200, BufferedImage.TYPE_BYTE_GRAY);
        var graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 200, 200);
        graphics.setColor(Color.BLACK);
        for (int x = 20; x < 180; x += 10) graphics.fillRect(x, 90, 1, 20);
        graphics.dispose();
        return image;
    }
}
