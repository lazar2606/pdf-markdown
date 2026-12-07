package ru.javacraft.pdfmarkdown.ocr.table;

import ru.javacraft.pdfmarkdown.ocr.OcrEngine;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Уточняет текст сложной таблицы по отдельным ячейкам, исключая перемешивание соседних колонок. */
record GridCellReader(OcrEngine engine, OcrOptions options, Path work) {
    /** Не принимает следы рамок за текст и сохраняет исходное чтение при неудачном уточнении. */
    String read(BufferedImage source, int left, int top, int right, int bottom, String fallback) throws IOException {
        if (fallback.codePoints().noneMatch(Character::isLetterOrDigit)) return "";
        if (fallback.codePoints().noneMatch(Character::isLetter)) return fallback;
        if (!fallback.contains(" ") && fallback.codePoints().anyMatch(Character::isDigit)) return fallback;
        BufferedImage image = crop(source, left, top, right, bottom);
        Path path = work.resolve("cell.png");
        try { if (!ImageIO.write(image, "png", path.toFile())) throw new IOException("PNG encoder unavailable"); }
        finally { image.flush(); }
        OcrPage page = engine.recognizeRegion(path, options);
        String text = String.join(" ", page.paragraphs().stream().flatMap(paragraph -> paragraph.lines().stream())
                .map(OcrPage.TextLine::text).toList());
        double confidence = page.paragraphs().stream().flatMap(paragraph -> paragraph.words().stream())
                .mapToDouble(OcrPage.Word::confidence).average().orElse(0);
        return confidence >= 45 && !text.isBlank() ? text : fallback;
    }

    /** Добавляет белые поля без изменения масштаба исходных букв. */
    private BufferedImage crop(BufferedImage source, int left, int top, int right, int bottom) {
        int pad = Math.max(12, options.dpi() / 10), width = right - left, height = bottom - top;
        BufferedImage image = new BufferedImage(width + pad * 2, height + pad * 2, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.drawImage(source, pad, pad, pad + width, pad + height, left, top, right, bottom, null);
        } finally { graphics.dispose(); }
        return image;
    }
}
