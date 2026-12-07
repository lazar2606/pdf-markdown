package ru.javacraft.pdfmarkdown;

import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.*;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.util.Matrix;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

/** Генераторы PDF для тестов конвертера и CLI. */
final class PdfFixtures {
    /** Запрещает создание экземпляров набора фикстур. */
    private PdfFixtures() { }

    @FunctionalInterface
    interface PageWriter {
        /** Рисует тестовую страницу в переданном потоке. */
        void draw(PDDocument document, PDPage page, PDPageContentStream stream) throws Exception;
    }

    /** Создаёт одностраничную фикстуру и закрывает все ресурсы перед проверкой. */
    static Path write(Path pdf, PageWriter writer) throws Exception {
        try (var document = new PDDocument()) {
            var page = new PDPage();
            document.addPage(page);
            try (var stream = new PDPageContentStream(document, page)) { writer.draw(document, page, stream); }
            document.save(pdf.toFile());
        }
        return pdf;
    }

    /** Создаёт документ со всеми основными типами форматирования. */
    static Path mixed(Path pdf) throws Exception { return write(pdf, PdfFixtures::drawMixed); }

    /** Рисует текст, список, ссылку, таблицу и иллюстрацию в заданном порядке. */
    private static void drawMixed(PDDocument document, PDPage page, PDPageContentStream stream) throws Exception {
        text(stream, PDType1Font.HELVETICA_BOLD, 20, 50, 740, "Readable document");
        text(stream, PDType1Font.HELVETICA, 11, 50, 700, "A paragraph continues");
        text(stream, PDType1Font.HELVETICA, 11, 50, 687, "on the next line.");
        text(stream, PDType1Font.HELVETICA, 11, 50, 655, "- First item");
        text(stream, PDType1Font.HELVETICA, 11, 50, 638, "- Second item");
        text(stream, PDType1Font.HELVETICA, 11, 50, 610, "Visit example");
        table(stream);
        stream.drawImage(LosslessFactory.createFromImage(document, image()), 50, 350, 100, 60);
        text(stream, PDType1Font.HELVETICA_OBLIQUE, 10, 50, 330, "Figure caption");
        addLink(page);
    }

    /** Добавляет внешнюю ссылку со скобками, требующими экранирования в Markdown. */
    private static void addLink(PDPage page) throws Exception {
        var link = new PDAnnotationLink();
        link.setRectangle(new PDRectangle(50, 608, 80, 12));
        var action = new PDActionURI();
        action.setURI("https://example.com/a(b)");
        link.setAction(action);
        page.getAnnotations().add(link);
    }

    /** Создаёт документ с кириллицей и символами, похожими на Markdown и HTML. */
    static Path unicode(Path pdf) throws Exception { return write(pdf, PdfFixtures::drawUnicode); }

    /** Использует встроенный тестовый шрифт с поддержкой кириллицы. */
    private static void drawUnicode(PDDocument document, PDPage page, PDPageContentStream stream) throws Exception {
        try (var fonts = PDDocument.class.getResourceAsStream("/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")) {
            var font = PDType0Font.load(document, fonts);
            text(stream, font, 12, 50, 750, "Привет, мир! <script> [текст] *звёзды* A|B");
        }
    }

    /** Создаёт скан и страницу с векторной диаграммой. */
    static Path scanAndVectors(Path pdf) throws Exception {
        try (var document = new PDDocument()) {
            addScan(document);
            addVectors(document);
            document.save(pdf.toFile());
        }
        return pdf;
    }

    /** Добавляет страницу без текстового слоя. */
    private static void addScan(PDDocument document) throws Exception {
        var page = new PDPage();
        document.addPage(page);
        try (var stream = new PDPageContentStream(document, page)) {
            stream.drawImage(LosslessFactory.createFromImage(document, image()), 50, 50, 400, 600);
        }
    }

    /** Добавляет векторную фигуру рядом с извлекаемым текстом. */
    private static void addVectors(PDDocument document) throws Exception {
        var page = new PDPage();
        document.addPage(page);
        try (var stream = new PDPageContentStream(document, page)) {
            text(stream, PDType1Font.HELVETICA, 12, 50, 750, "Vector diagram");
            stream.setNonStrokingColor(Color.RED);
            stream.addRect(100, 200, 100, 100);
            stream.fill();
        }
    }

    /** Создаёт изображение во вложенной форме на повёрнутой обрезанной странице. */
    static Path form(Path pdf) throws Exception { return write(pdf, PdfFixtures::drawForm); }

    /** Рисует текст внутри и вне смещённого CropBox с учётом поворота страницы. */
    static Path croppedText(Path pdf, int rotation, boolean visibleText) throws Exception {
        return write(pdf, (document, page, stream) -> {
            page.setCropBox(new PDRectangle(120, 120, 300, 240));
            page.setRotation(rotation);
            if (visibleText) rotatedText(stream, rotation, 240, "Inside crop");
            rotatedText(stream, rotation, 490, "Outside crop");
        });
    }

    /** Рисует строку, которая остаётся горизонтальной при показе повёрнутой страницы. */
    private static void rotatedText(PDPageContentStream stream, int rotation, float y, String value) throws Exception {
        stream.saveGraphicsState();
        stream.transform(Matrix.getRotateInstance(Math.toRadians(rotation), 250, y));
        text(stream, PDType1Font.HELVETICA, 12, 0, 0, value);
        stream.restoreGraphicsState();
    }

    /** Применяет CropBox, поворот и смещение вложенного изображения. */
    private static void drawForm(PDDocument document, PDPage page, PDPageContentStream stream) throws Exception {
        page.setMediaBox(new PDRectangle(400, 400));
        page.setCropBox(new PDRectangle(20, 20, 300, 300));
        page.setRotation(90);
        text(stream, PDType1Font.HELVETICA, 10, 50, 250, "Image in a form");
        stream.saveGraphicsState();
        stream.transform(Matrix.getTranslateInstance(50, 100));
        stream.drawForm(imageForm(document));
        stream.restoreGraphicsState();
    }

    /** Создаёт Form XObject с растровым изображением. */
    private static PDFormXObject imageForm(PDDocument document) throws Exception {
        var form = new PDFormXObject(document);
        form.setResources(new PDResources());
        form.setBBox(new PDRectangle(100, 60));
        try (var stream = new PDFormContentStream(form)) {
            stream.drawImage(LosslessFactory.createFromImage(document, image()), 0, 0, 100, 60);
        }
        return form;
    }

    /** Создаёт колонки прозы с цифрами и отдельную таблицу без рамок. */
    static Path columns(Path pdf) throws Exception { return write(pdf, PdfFixtures::drawColumns); }

    /** Рисует два разных типа выравнивания для проверки порядка чтения и таблиц. */
    private static void drawColumns(PDDocument document, PDPage page, PDPageContentStream stream) throws Exception {
        for (int index = 0; index < 4; index++) {
            text(stream, PDType1Font.HELVETICA, 11, 50, 700 - index * 13, "Left column words line " + index + " continue.");
            text(stream, PDType1Font.HELVETICA, 11, 330, 700 - index * 13, "Right column words line " + index + " continue.");
        }
        for (int index = 0; index < 4; index++) {
            text(stream, PDType1Font.HELVETICA, 11, 50, 500 - index * 18, index == 0 ? "Item" : "Item " + index);
            text(stream, PDType1Font.HELVETICA, 11, 200, 500 - index * 18, index == 0 ? "Count" : "" + index * 10);
            text(stream, PDType1Font.HELVETICA, 11, 300, 500 - index * 18, index == 0 ? "Price" : "$" + index * 2);
        }
    }

    /** Создаёт таблицу с пустой ячейкой для проверки предупреждений. */
    static Path sparseTable(Path pdf) throws Exception { return write(pdf, PdfFixtures::drawSparseTable); }

    /** Оставляет одну из четырёх ячеек таблицы пустой. */
    private static void drawSparseTable(PDDocument document, PDPage page, PDPageContentStream stream) throws Exception {
        grid(stream);
        text(stream, PDType1Font.HELVETICA, 10, 56, 513, "Name");
        text(stream, PDType1Font.HELVETICA, 10, 156, 513, "Value");
        text(stream, PDType1Font.HELVETICA, 10, 56, 488, "Missing value");
    }

    /** Создаёт три страницы с колонтитулами и различными заголовками глав. */
    static Path margins(Path pdf) throws Exception {
        try (var document = new PDDocument()) {
            for (int number = 1; number <= 3; number++) addMarginPage(document, number);
            document.save(pdf.toFile());
        }
        return pdf;
    }

    /** Рисует повторяющиеся колонтитулы и уникальный заголовок одной главы. */
    private static void addMarginPage(PDDocument document, int number) throws Exception {
        var page = new PDPage();
        document.addPage(page);
        try (var stream = new PDPageContentStream(document, page)) {
            text(stream, PDType1Font.HELVETICA, 9, 50, 820, "Running header " + number);
            text(stream, PDType1Font.HELVETICA_BOLD, 18, 50, 750, "Chapter " + number);
            text(stream, PDType1Font.HELVETICA, 11, 50, 710, "This is the body text of this document.");
            text(stream, PDType1Font.HELVETICA, 9, 50, 20, "Page " + number);
        }
    }

    /** Создаёт PDF с паролями владельца и читателя и запретом извлечения текста. */
    static Path encrypted(Path pdf) throws Exception {
        try (var document = new PDDocument()) {
            document.addPage(new PDPage());
            var permissions = new AccessPermission();
            permissions.setCanExtractContent(false);
            var policy = new StandardProtectionPolicy("owner", "reader", permissions);
            policy.setEncryptionKeyLength(128);
            document.protect(policy);
            document.save(pdf.toFile());
        }
        return pdf;
    }

    /** Возвращает контрастное изображение для проверки геометрии экспорта. */
    private static BufferedImage image() {
        var image = new BufferedImage(100, 60, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.BLUE);
        graphics.fillRect(0, 0, 100, 60);
        graphics.dispose();
        return image;
    }

    /** Рисует одну строку указанным шрифтом в PDF-координатах. */
    private static void text(PDPageContentStream stream, PDFont font, int size, float x, float y, String value) throws Exception {
        stream.beginText();
        stream.setFont(font, size);
        stream.newLineAtOffset(x, y);
        stream.showText(value);
        stream.endText();
    }

    /** Рисует сетку и содержимое простой таблицы из двух строк. */
    private static void table(PDPageContentStream stream) throws Exception {
        grid(stream);
        text(stream, PDType1Font.HELVETICA, 10, 56, 513, "Name");
        text(stream, PDType1Font.HELVETICA, 10, 156, 513, "Value");
        text(stream, PDType1Font.HELVETICA, 10, 56, 488, "Alpha");
        text(stream, PDType1Font.HELVETICA, 10, 156, 488, "42");
    }

    /** Рисует рамки четырёх ячеек без текстового содержимого. */
    private static void grid(PDPageContentStream stream) throws Exception {
        for (int y : new int[]{480, 505, 530}) { stream.moveTo(50, y); stream.lineTo(250, y); }
        for (int x : new int[]{50, 150, 250}) { stream.moveTo(x, 480); stream.lineTo(x, 530); }
        stream.stroke();
    }
}
