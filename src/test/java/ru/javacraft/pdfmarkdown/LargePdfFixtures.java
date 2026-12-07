package ru.javacraft.pdfmarkdown;

import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

/** Создаёт большие документы с независимым растровым ресурсом на каждой странице. */
final class LargePdfFixtures {
    /** Запрещает создание экземпляров генератора. */
    private LargePdfFixtures() { }

    /** Создаёт небольшой текстовый PDF для проверки границы числа страниц. */
    static Path text(Path path, int pages) throws Exception {
        try (var document = new PDDocument(MemoryUsageSetting.setupTempFileOnly())) {
            for (int number = 1; number <= pages; number++) append(document, number, false, false);
            document.save(path.toFile());
        }
        return path;
    }

    /** Сохраняет 500 отдельных JPEG, чтобы повторное использование одного изображения не скрывало рост памяти. */
    static Path illustrated(Path path, boolean scanned) throws Exception {
        try (var document = new PDDocument(MemoryUsageSetting.setupTempFileOnly())) {
            for (int number = 1; number <= 500; number++) append(document, number, true, scanned);
            document.save(path.toFile());
        }
        return path;
    }

    /** Рисует страницу со сканом либо с текстовым слоем и изображением. */
    private static void append(PDDocument document, int number, boolean illustrated, boolean scanned) throws Exception {
        var page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        try (var stream = new PDPageContentStream(document, page)) {
            if (illustrated) drawScan(document, stream, number);
            if (!scanned) {
                stream.beginText();
                stream.setFont(PDType1Font.HELVETICA, 14);
                stream.newLineAtOffset(60, 300);
                stream.showText("Digital memory page " + number);
                stream.endText();
            }
        }
    }

    /** Сжимает независимый растр, освобождая исходные пиксели после добавления страницы. */
    private static void drawScan(PDDocument document, PDPageContentStream stream, int number) throws Exception {
        BufferedImage image = image(number);
        try {
            stream.drawImage(JPEGFactory.createFromImage(document, image, .85f, 150), 0, 0,
                    PDRectangle.A4.getWidth(), PDRectangle.A4.getHeight());
        } finally { image.flush(); }
    }

    /** Рисует читаемый скан A4 около 150 DPI с уникальным номером страницы. */
    private static BufferedImage image(int number) {
        var image = new BufferedImage(1240, 1754, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.setColor(Color.BLACK);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 40));
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.drawString("Memory scan", 120, 180);
            graphics.drawString("Document page " + number, 120, 260);
            graphics.drawString("Customer Alpha", 120, 340);
            graphics.drawString("Total 125.50", 120, 420);
        } finally { graphics.dispose(); }
        return image;
    }
}
