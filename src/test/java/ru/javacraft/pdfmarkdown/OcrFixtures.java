package ru.javacraft.pdfmarkdown;

import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import ru.javacraft.pdfmarkdown.model.Layout.Box;
import ru.javacraft.pdfmarkdown.model.Layout.Glyph;
import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;

final class OcrFixtures {
    /** Запрещает создание экземпляров набора OCR-фикстур. */
    private OcrFixtures() { }

    /** Создаёт PDF без текстового слоя с читаемым английским и русским текстом на изображении. */
    static Path scan(Path pdf) throws Exception {
        try (var document = new PDDocument()) {
            appendScan(document);
            document.save(pdf.toFile());
        }
        return pdf;
    }

    /** Добавляет в документ растровую страницу с русским и английским текстом без текстового слоя. */
    static void appendScan(PDDocument document) throws Exception {
        var page = new PDPage(PDRectangle.LETTER);
        document.addPage(page);
        try (var stream = new PDPageContentStream(document, page)) {
            stream.drawImage(LosslessFactory.createFromImage(document, image()), 0, 0, 612, 792);
        }
    }

    /** Рисует контрастный текст скана без зависимости от файлов системных шрифтов. */
    private static BufferedImage image() {
        var image = new BufferedImage(1224, 1584, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 1224, 1584);
        graphics.setColor(Color.BLACK);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 40));
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.drawString("OCR invoice", 120, 180);
        graphics.drawString("Customer Alpha", 120, 260);
        graphics.drawString("Total 125.50", 120, 340);
        graphics.drawString("Привет мир", 120, 420);
        graphics.dispose();
        return image;
    }

    /** Возвращает распознанные слова для независимой от Tesseract проверки конвертера. */
    static List<Glyph> words() {
        return List.of(new Glyph("Hello", new Box(50, 50, 80, 65), 16, 5, false, false, false),
                new Glyph("мир", new Box(86, 50, 110, 65), 16, 5, false, false, false),
                new Glyph("<script>", new Box(50, 90, 110, 105), 16, 5, false, false, false));
    }

    /** Возвращает минимальный валидный TSV с разными высотами слов одной строки. */
    static String tsv() {
        return "level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\tleft\ttop\twidth\theight\tconf\ttext\n"
                + "4\t1\t1\t1\t1\t0\t200\t200\t400\t80\t-1\t\n"
                + "5\t1\t1\t1\t1\t1\t200\t210\t160\t60\t95\tHello\n"
                + "5\t1\t1\t1\t1\t2\t400\t200\t200\t80\t96\tмир\n";
    }
}
