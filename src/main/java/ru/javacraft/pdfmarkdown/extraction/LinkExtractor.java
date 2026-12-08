package ru.javacraft.pdfmarkdown.extraction;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import ru.javacraft.pdfmarkdown.render.Markdown;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import static ru.javacraft.pdfmarkdown.model.Layout.*;

public final class LinkExtractor {
    /** Запрещает создание экземпляров извлекателя ссылок. */
    private LinkExtractor() { }

    /** Извлекает только внешние ссылки с разрешёнными схемами адресов. */
    public static List<Link> links(PDPage page) throws IOException {
        return links(null, page);
    }

    /** Извлекает внешние ссылки и разрешает внутренние цели в исходном дереве страниц. */
    public static List<Link> links(PDDocument document, PDPage page) throws IOException {
        List<Link> result = new ArrayList<>();
        for (PDAnnotation annotation : page.getAnnotations()) {
            if (annotation instanceof PDAnnotationLink link) {
                String uri = target(document, link);
                if (uri != null && link.getRectangle() != null) result.add(new Link(box(page, link.getRectangle()), uri));
            }
        }
        return result;
    }

    /** Разрешает только веб-адреса, почту и переходы внутри текущего PDF. */
    private static String target(PDDocument document, PDAnnotationLink link) {
        if (link.getAction() instanceof PDActionURI action) {
            return action.getURI() == null ? null : Markdown.safeUri(action.getURI());
        }
        if (document == null) return null;
        try {
            if (link.getAction() instanceof PDActionGoTo action) return anchor(document, action.getDestination());
            return link.getAction() == null ? anchor(document, link.getDestination()) : null;
        } catch (IOException | IllegalArgumentException ignored) {
            return null;
        }
    }

    /** Преобразует именованный или прямой переход в существующий якорь Markdown. */
    private static String anchor(PDDocument document, PDDestination destination) throws IOException {
        if (destination instanceof PDNamedDestination named) {
            destination = document.getDocumentCatalog().findNamedDestinationPage(named);
        }
        if (!(destination instanceof PDPageDestination target)) return null;
        PDPage page = target.getPage();
        int index = page == null ? target.getPageNumber() : document.getPages().indexOf(page);
        return index >= 0 && index < document.getNumberOfPages() ? "#page-" + (index + 1) : null;
    }

    /** Переводит прямоугольник аннотации в координаты видимой страницы. */
    private static Box box(PDPage page, PDRectangle rectangle) {
        return PageGraphics.displayBox(page, rectangle.getLowerLeftX(), rectangle.getLowerLeftY(),
                rectangle.getUpperRightX(), rectangle.getUpperRightY());
    }
}
