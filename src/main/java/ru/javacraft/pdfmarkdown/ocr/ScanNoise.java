package ru.javacraft.pdfmarkdown.ocr;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

/** Отличает точечный шум от связных штрихов текста до применения медианного фильтра. */
final class ScanNoise {
    /** Запрещает создание экземпляров анализатора. */
    private ScanNoise() { }

    /** Читает уже ограниченный по размеру OCR-растр и освобождает пиксельный буфер. */
    static boolean detected(Path path) throws IOException {
        BufferedImage image = ImageIO.read(path.toFile());
        if (image == null) throw new IOException("Cannot inspect OCR image");
        try { return detected(image); }
        finally { image.flush(); }
    }

    /** Требует много изолированных точек на преимущественно светлом фоне, не фильтруя фотографии. */
    static boolean detected(BufferedImage image) {
        long black = 0, isolated = 0;
        for (int y = 2; y < image.getHeight() - 2; y++) {
            for (int x = 2; x < image.getWidth() - 2; x++) {
                if (!dark(image, x, y)) continue;
                black++;
                if (neighbours(image, x, y) <= 4 && clearBoundary(image, x, y)) isolated++;
            }
        }
        long pixels = (long) image.getWidth() * image.getHeight();
        return black > 0 && black < pixels * .08 && isolated > pixels * .0005 && isolated > black * .04;
    }

    /** Проверяет окно 5×5, чтобы не принимать углы букв и тонкие штрихи за отдельные точки. */
    private static int neighbours(BufferedImage image, int x, int y) {
        int count = 0;
        for (int row = y - 2; row <= y + 2; row++) {
            for (int column = x - 2; column <= x + 2; column++) if (dark(image, column, row)) count++;
        }
        return count;
    }

    /** Исключает концы тонких линий: связный штрих выходит на внешнюю границу окна. */
    private static boolean clearBoundary(BufferedImage image, int x, int y) {
        for (int offset = -2; offset <= 2; offset++) {
            if (dark(image, x + offset, y - 2) || dark(image, x + offset, y + 2)
                    || dark(image, x - 2, y + offset) || dark(image, x + 2, y + offset)) return false;
        }
        return true;
    }

    /** Использует яркость, а не конкретный формат хранения пикселей BufferedImage. */
    private static boolean dark(BufferedImage image, int x, int y) {
        if (image.getType() == BufferedImage.TYPE_BYTE_GRAY) return image.getRaster().getSample(x, y, 0) < 128;
        int rgb = image.getRGB(x, y);
        return ((rgb >> 16 & 255) * 299 + (rgb >> 8 & 255) * 587 + (rgb & 255) * 114) < 128000;
    }
}
