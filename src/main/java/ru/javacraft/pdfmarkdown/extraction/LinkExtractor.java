package ru.javacraft.pdfmarkdown.extraction;

import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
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
        List<Link> result = new ArrayList<>();
        for (PDAnnotation annotation : page.getAnnotations()) {
            if (annotation instanceof PDAnnotationLink link && link.getAction() instanceof PDActionURI action) {
                addLink(page, link, action, result);
            }
        }
        return result;
    }

    /** Добавляет ссылку с координатами, учитывающими CropBox и поворот. */
    private static void addLink(PDPage page, PDAnnotationLink link, PDActionURI action, List<Link> result) {
        String uri = action.getURI() == null ? null : Markdown.safeUri(action.getURI());
        PDRectangle rectangle = link.getRectangle();
        if (uri != null && rectangle != null) {
            Box box = PageGraphics.displayBox(page, rectangle.getLowerLeftX(), rectangle.getLowerLeftY(),
                    rectangle.getUpperRightX(), rectangle.getUpperRightY());
            result.add(new Link(box, uri));
        }
    }
}
