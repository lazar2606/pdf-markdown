package ru.javacraft.pdfmarkdown.ocr;

import org.bytedeco.javacpp.IntPointer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;
import static org.bytedeco.leptonica.global.leptonica.pixGetPixel;

/** Проверяет удаление шума без изменения исходного изображения или крупных чёрных областей. */
@DisabledIfSystemProperty(named = "pdf.ocr.integration.enabled", matches = "(?i)false")
class NativeImageTest {
    @TempDir Path temp;

    /** Удаляет отдельную точку, сохраняя центр штриха и оригинальный нефильтрованный буфер. */
    @Test void removesIsolatedNoiseAndPreservesStroke() throws Exception {
        Path input = image();
        try (NativeImage original = NativeImage.load(input, false); NativeImage filtered = NativeImage.load(input, true);
             IntPointer pixel = new IntPointer(1)) {
            pixGetPixel(filtered.value(), 7, 7, pixel);
            assertThat(pixel.get()).isEqualTo(255);
            pixGetPixel(filtered.value(), 3, 3, pixel);
            assertThat(pixel.get()).isZero();
            pixGetPixel(original.value(), 7, 7, pixel);
            assertThat(pixel.get()).isZero();
        }
    }

    /** Создаёт белый фон с чёрным квадратом и отдельным шумовым пикселем. */
    private Path image() throws Exception {
        BufferedImage image = new BufferedImage(9, 9, BufferedImage.TYPE_BYTE_GRAY);
        for (int y = 0; y < 9; y++) for (int x = 0; x < 9; x++) image.setRGB(x, y, Color.WHITE.getRGB());
        for (int y = 2; y <= 4; y++) for (int x = 2; x <= 4; x++) image.setRGB(x, y, Color.BLACK.getRGB());
        image.setRGB(7, 7, Color.BLACK.getRGB());
        Path path = temp.resolve("noise.png");
        ImageIO.write(image, "png", path.toFile());
        image.flush();
        return path;
    }
}
