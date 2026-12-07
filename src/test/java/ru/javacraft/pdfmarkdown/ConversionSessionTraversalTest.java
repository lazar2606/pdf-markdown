package ru.javacraft.pdfmarkdown;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDPageTree;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.javacraft.pdfmarkdown.conversion.ConversionSession;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class ConversionSessionTraversalTest {
    @TempDir Path temp;

    /** Измеряет полные обходы дерева без привязки ко времени выполнения. */
    @Test void visitsEachSourcePageOncePerConversionPass() throws Exception {
        int pages = 12;
        try (CountingDocument document = new CountingDocument()) {
            for (int page = 1; page <= pages; page++) addTextPage(document, page);
            var session = new ConversionSession(document, temp, ConversionOptions.defaults(), (image, options) -> List.of());
            var result = session.convert();
            assertThat(result.pages()).isEqualTo(pages);
            assertThat(Files.readString(result.markdown())).contains("Text on page 1", "Text on page 12");
            assertThat(document.visits).isEqualTo(2 * pages);
        }
    }

    /** Добавляет цифровую страницу с уникальным содержимым. */
    private static void addTextPage(PDDocument document, int number) throws Exception {
        var page = new PDPage();
        document.addPage(page);
        try (var stream = new PDPageContentStream(document, page)) {
            stream.beginText();
            stream.setFont(PDType1Font.HELVETICA, 12);
            stream.newLineAtOffset(72, 400);
            stream.showText("Text on page " + number);
            stream.endText();
        }
    }

    private static final class CountingDocument extends PDDocument {
        private int visits;

        /** Считает страницы, запрошенные через итераторы исходного дерева. */
        @Override public PDPageTree getPages() {
            return new PDPageTree(super.getPages().getCOSObject()) {
                /** Оборачивает итератор дерева без изменения страниц или их порядка. */
                @Override public Iterator<PDPage> iterator() { return counting(super.iterator()); }
            };
        }

        /** Увеличивает счётчик только при чтении элемента. */
        private Iterator<PDPage> counting(Iterator<PDPage> pages) {
            return new Iterator<>() {
                /** Передаёт запрос о наличии следующей страницы в PDFBox. */
                @Override public boolean hasNext() { return pages.hasNext(); }

                /** Учитывает очередную страницу дерева. */
                @Override public PDPage next() {
                    PDPage page = pages.next();
                    visits++;
                    return page;
                }
            };
        }
    }
}
