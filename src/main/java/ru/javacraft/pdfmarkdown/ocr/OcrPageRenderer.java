package ru.javacraft.pdfmarkdown.ocr;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import ru.javacraft.pdfmarkdown.ConversionException;
import ru.javacraft.pdfmarkdown.ConversionOptions;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import static ru.javacraft.pdfmarkdown.ConversionException.Reason.LIMIT_EXCEEDED;

final class OcrPageRenderer {
    /** Запрещает создание экземпляров рендерера входных изображений OCR. */
    private OcrPageRenderer() { }

    /** Создаёт временный PNG для OCR с отдельным DPI и общим лимитом пикселей. */
    static void write(PDDocument document, int page, Path image, ConversionOptions options) throws IOException {
        write(document, page, image, options, options.ocr().dpi());
    }

    /** Использует выбранное для страницы разрешение с прежним общим ограничением памяти. */
    static void write(PDDocument document, int page, Path image, ConversionOptions options, int dpi) throws IOException {
        checkPixels(document.getPage(page - 1), options, dpi);
        PDFRenderer renderer = new PDFRenderer(document);
        renderer.setSubsamplingAllowed(true);
        BufferedImage rendered = renderer.renderImageWithDPI(page - 1, dpi, ImageType.GRAY);
        try {
            if (!ImageIO.write(rendered, "png", image.toFile())) throw new IOException("PNG encoder unavailable");
        } finally {
            rendered.flush();
        }
    }

    /** Проверяет размеры страницы до выделения пиксельного буфера OCR. */
    private static void checkPixels(PDPage page, ConversionOptions options, int dpi) throws ConversionException {
        double scale = dpi / 72d;
        double pixels = Math.ceil(page.getCropBox().getWidth() * scale) * Math.ceil(page.getCropBox().getHeight() * scale);
        if (!Double.isFinite(pixels) || pixels < 1 || pixels > options.maxRenderedPixels()) {
            throw new ConversionException(LIMIT_EXCEEDED, "OCR page exceeds rendering pixel limit");
        }
    }
}
