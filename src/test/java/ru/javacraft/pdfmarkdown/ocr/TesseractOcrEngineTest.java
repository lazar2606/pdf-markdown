package ru.javacraft.pdfmarkdown.ocr;

import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.tesseract.ETEXT_DESC;
import org.bytedeco.tesseract.TessBaseAPI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;
import static org.bytedeco.tesseract.global.tesseract.OEM_LSTM_ONLY;

@DisabledIfSystemProperty(named = "pdf.ocr.integration.enabled", matches = "(?i)false")
class TesseractOcrEngineTest {
    @TempDir Path temp;

    /** Проверяет работу реального второго прохода после истечения первого срока. */
    @Test void contentsRetryStartsWithAFreshDeadline() throws Exception {
        var options = new OcrOptions(true, "rus", 30, 200, 3, false, true);
        try (var models = new OcrModelReader(null); var api = new DeadlineProbe();
             var image = NativeImage.load(contentsImage(), false)) {
            int status = api.Init("pdf-markdown-bundled-tessdata", 0, options.languages(), OEM_LSTM_ONLY,
                    (BytePointer) null, 0, null, null, false, models);
            models.verify();
            assertThat(status).isZero();
            api.SetPageSegMode(options.pageSegMode());
            api.SetImage(image.value());
            api.SetSourceResolution(options.dpi());
            assertThat(new TesseractOcrEngine().recognize(api, options, false).isContents()).isTrue();
            assertThat(api.passes).isEqualTo(2);
        }
    }

    /** Рисует оглавление встроенным шрифтом, не полагаясь на шрифты ОС. */
    private Path contentsImage() throws Exception {
        var image = new BufferedImage(1000, 700, BufferedImage.TYPE_BYTE_GRAY);
        var graphics = image.createGraphics();
        try (var font = getClass().getResourceAsStream("/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")) {
            var face = Font.createFont(Font.TRUETYPE_FONT, font);
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.setColor(Color.BLACK);
            graphics.setFont(face.deriveFont(52f));
            graphics.drawString("Содержание", 90, 130);
            graphics.setFont(face.deriveFont(32f));
            for (int number = 1; number <= 6; number++)
                graphics.drawString("Глава " + number + ". Практические примеры   " + (number * 10), 90, 170 + number * 58);
        } finally { graphics.dispose(); }
        Path png = temp.resolve("contents.png");
        ImageIO.write(image, "png", png.toFile());
        return png;
    }

    private static final class DeadlineProbe extends TessBaseAPI {
        private int passes;

        /** Даёт первому проходу завершиться, затем имитирует истечение его срока перед повтором. */
        @Override public int Recognize(ETEXT_DESC monitor) {
            if (++passes == 2) assertThat(monitor.deadline_exceeded()).as("second pass deadline").isFalse();
            int status = super.Recognize(monitor);
            if (passes == 1) {
                monitor.set_deadline_msecs(1);
                while (!monitor.deadline_exceeded()) Thread.onSpinWait();
            }
            return status;
        }
    }
}
