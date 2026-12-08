package ru.javacraft.pdfmarkdown;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentNameDictionary;
import org.apache.pdfbox.pdmodel.PDDestinationNameTreeNode;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

/** Проверяет форму таблиц, нумерацию и ссылки на цифровых страницах. */
class DigitalLayoutRegressionTest {
    @TempDir Path temp;
    private final PdfMarkdownConverter converter = new PdfMarkdownConverter();

    /** Исключает заливки из сетки, сохраняет XPath один раз и переносит ссылку ячейки. */
    @Test void preservesShadedGridAndCellTextWithLink() throws Exception {
        Path input = PdfFixtures.write(temp.resolve("shaded.pdf"), (document, page, stream) -> {
            shadedGrid(stream);
            var link = annotation(page, 58, 510, 34, 12);
            var action = new PDActionURI();
            action.setURI("https://example.com/schema");
            link.setAction(action);
        });
        var result = converter.convert(input, temp.resolve("grid"));
        String markdown = Files.readString(result.markdown());
        assertThat(result.tables()).isEqualTo(1);
        assertThat(markdown).contains("| Value | XPath |",
                "| [Guide](https://example.com/schema) | xsd:schema/xsd:element\\[@name='entry'\\] |",
                "| Other | xsd:attribute\\[@name='type' and @use='required'\\] |");
        assertThat(markdown.split("xsd:schema", -1)).hasSize(2);
    }

    /** При незамкнутой сетке оставляет текст редактируемым и добавляет исходный снимок. */
    @Test void retainsTextOfIncompleteGrid() throws Exception {
        Path input = PdfFixtures.write(temp.resolve("incomplete.pdf"), (document, page, stream) -> incompleteGrid(stream));
        var result = converter.convert(input, temp.resolve("incomplete"));
        assertThat(result.tables()).isZero();
        assertThat(Files.readString(result.markdown())).contains("First", "Second", "Third", "assets/page-0001.png");
        assertThat(result.warnings()).extracting(ConversionResult.Warning::code).contains("TABLE_LAYOUT_REVIEW", "PAGE_PREVIEW");
    }

    /** Держит нумерованные пункты списком и сохраняет настоящую таблицу из двух колонок. */
    @Test void distinguishesNumberedListFromTwoColumnTable() throws Exception {
        Path input = PdfFixtures.write(temp.resolve("list.pdf"), (document, page, stream) -> listsAndTable(stream));
        var result = converter.convert(input, temp.resolve("list"));
        assertThat(result.tables()).isEqualTo(1);
        assertThat(Files.readString(result.markdown())).contains("1. First item", "2. Second item", "3. Third item",
                "| Item | Count |", "| Beta | 20 |").doesNotContain("| 1. |");
    }

    /** Разрешает прямой и именованный переход к якорю второй страницы. */
    @Test void mapsInternalDestinationsToMarkdownPageAnchors() throws Exception {
        Path input = PdfFixtures.write(temp.resolve("links.pdf"), (document, page, stream) -> internalLinks(document, page, stream));
        var result = converter.convert(input, temp.resolve("links"));
        assertThat(Files.readString(result.markdown())).contains("[Direct](#page-2)", "[Named](#page-2)", "<a id=\"page-2\"></a>");
    }

    /** Рисует цветные фоны с полями и тонкими заполненными границами в стиле офисного PDF. */
    private static void shadedGrid(PDPageContentStream stream) throws IOException {
        stream.setNonStrokingColor(Color.LIGHT_GRAY);
        for (int x : new int[]{50, 150}) {
            fill(stream, x, 525, x == 50 ? 100 : 250, 25);
            fill(stream, x + 5, 530, x == 50 ? 90 : 240, 15);
        }
        stream.setNonStrokingColor(Color.BLACK);
        for (int y : new int[]{500, 525, 550, 475}) fill(stream, 50, y - .25f, 350, .5f);
        for (int x : new int[]{50, 150, 400}) fill(stream, x - .25f, 475, .5f, 75);
        text(stream, 58, 535, "Value");
        text(stream, 158, 535, "XPath");
        text(stream, 58, 513, "Guide");
        text(stream, 151, 515, "xsd:schema/xs");
        text(stream, 151, 503, "d:element[@name='entry']");
        text(stream, 58, 488, "Other");
        text(stream, 151, 491, "xsd:attribute[@name='type' and ");
        text(stream, 151, 479, "@use='required']");
    }

    /** Рисует три ячейки, образующие неполный прямоугольник. */
    private static void incompleteGrid(PDPageContentStream stream) throws IOException {
        for (int y : new int[]{450, 475, 500}) {
            stream.moveTo(50, y);
            stream.lineTo(y == 450 ? 150 : 250, y);
        }
        for (int x : new int[]{50, 150, 250}) {
            stream.moveTo(x, x == 250 ? 475 : 450);
            stream.lineTo(x, 500);
        }
        stream.stroke();
        text(stream, 58, 487, "First");
        text(stream, 158, 487, "Second");
        text(stream, 58, 463, "Third");
    }

    /** Оставляет широкий отступ между маркером и подписью каждого пункта. */
    private static void listsAndTable(PDPageContentStream stream) throws IOException {
        String[] items = {"First item", "Second item", "Third item"};
        for (int index = 0; index < items.length; index++) {
            stream.beginText();
            stream.setFont(PDType1Font.HELVETICA_BOLD, 10);
            stream.newLineAtOffset(55, 680 - index * 15);
            stream.showText((index + 1) + ".");
            stream.endText();
            text(stream, 115, 680 - index * 15, items[index]);
        }
        String[][] cells = {{"Item", "Count"}, {"Alpha", "10"}, {"Beta", "20"}, {"Gamma", "30"}};
        for (int row = 0; row < cells.length; row++) {
            text(stream, 55, 555 - row * 15, cells[row][0]);
            text(stream, 200, 555 - row * 15, cells[row][1]);
        }
    }

    /** Связывает два коротких заголовка со второй страницей через разные типы назначения. */
    private static void internalLinks(PDDocument document, PDPage page, PDPageContentStream stream) throws IOException {
        var next = new PDPage();
        document.addPage(next);
        try (var nextStream = new PDPageContentStream(document, next)) { text(nextStream, 55, 650, "Destination"); }
        var destination = new PDPageFitDestination();
        destination.setPage(next);
        text(stream, 55, 650, "Direct");
        text(stream, 55, 620, "Named");
        annotation(page, 55, 648, 32, 13).setDestination(destination);
        var tree = new PDDestinationNameTreeNode();
        tree.setNames(Map.of("appendix", destination));
        var names = new PDDocumentNameDictionary(document.getDocumentCatalog());
        names.setDests(tree);
        document.getDocumentCatalog().setNames(names);
        var action = new PDActionGoTo();
        action.setDestination(new PDNamedDestination("appendix"));
        annotation(page, 55, 618, 32, 13).setAction(action);
    }

    /** Крепит прямоугольник ссылки к странице. */
    private static PDAnnotationLink annotation(PDPage page, float x, float y, float width, float height) throws IOException {
        var link = new PDAnnotationLink();
        link.setRectangle(new PDRectangle(x, y, width, height));
        page.getAnnotations().add(link);
        return link;
    }

    /** Рисует один заполненный прямоугольник. */
    private static void fill(PDPageContentStream stream, float x, float y, float width, float height) throws IOException {
        stream.addRect(x, y, width, height);
        stream.fill();
    }

    /** Рисует строку шрифтом, доступным в любой сборке PDFBox. */
    private static void text(PDPageContentStream stream, float x, float y, String value) throws IOException {
        stream.beginText();
        stream.setFont(PDType1Font.HELVETICA, 10);
        stream.newLineAtOffset(x, y);
        stream.showText(value);
        stream.endText();
    }
}
