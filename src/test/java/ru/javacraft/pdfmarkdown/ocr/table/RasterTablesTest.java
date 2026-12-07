package ru.javacraft.pdfmarkdown.ocr.table;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.assertThat;

/** Защищает исходный временный растр от потери содержимого при неудачном распознавании сетки. */
class RasterTablesTest {
    @TempDir Path temp;

    /** Не маскирует таблицу, когда движок не подтвердил ни одну из четырёх ориентаций. */
    @Test void leavesUnreadableGridForOriginalPageOcr() throws Exception {
        Path path = image();
        byte[] original = Files.readAllBytes(path);
        var calls = new AtomicInteger();
        var result = RasterTables.recognize(path, OcrOptions.defaults().withEnabled(true), (input, options) -> {
            calls.incrementAndGet();
            return List.of();
        });
        assertThat(calls.get()).isEqualTo(4);
        assertThat(result.tables()).isEmpty();
        assertThat(result.orientations()).isEmpty();
        assertThat(Files.readAllBytes(path)).containsExactly(original);
    }

    /** Создаёт пустую, но геометрически корректную таблицу, которую нельзя считать распознанной. */
    private Path image() throws Exception {
        var image = new BufferedImage(600, 500, BufferedImage.TYPE_BYTE_GRAY);
        var graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 600, 500);
        graphics.setColor(Color.BLACK);
        for (int x = 50; x <= 500; x += 150) graphics.drawLine(x, 100, x, 340);
        for (int y = 100; y <= 340; y += 80) graphics.drawLine(50, y, 500, y);
        graphics.dispose();
        Path path = temp.resolve("unreadable-grid.png");
        ImageIO.write(image, "png", path.toFile());
        image.flush();
        return path;
    }
}
