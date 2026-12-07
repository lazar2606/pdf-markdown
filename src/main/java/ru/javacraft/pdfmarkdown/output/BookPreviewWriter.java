package ru.javacraft.pdfmarkdown.output;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

/** Сохраняет контрольный снимок книжной страницы без дублирования большого PNG-растра. */
final class BookPreviewWriter {
    /** Запрещает создание экземпляров писателя JPEG. */
    private BookPreviewWriter() { }

    /** Использует JPEG с качеством 90%; отдельно вырезанные иллюстрации остаются PNG. */
    static void write(BufferedImage image, Path file) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ImageOutputStream output = ImageIO.createImageOutputStream(file.toFile())) {
            if (output == null) throw new IOException("Cannot create book preview");
            writer.setOutput(output);
            ImageWriteParam parameters = writer.getDefaultWriteParam();
            parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parameters.setCompressionQuality(.9f);
            writer.write(null, new IIOImage(image, null, null), parameters);
        } finally {
            writer.dispose();
        }
    }
}
