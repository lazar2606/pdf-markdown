package ru.javacraft.pdfmarkdown.extraction;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageTree;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;

/** Даёт PDFBox и Tabula доступ к одной исходной странице без копирования её ресурсов. */
final class SinglePageDocument extends PDDocument {
    private final PDPageTree pages;

    /** Оставляет страницу в исходном дереве, сохраняя унаследованные атрибуты и кеш ресурсов. */
    SinglePageDocument(PDPage page) {
        pages = new PDPageTree() {
            /** Возвращает исходную страницу без изменения родителя. */
            @Override public PDPage get(int index) {
                Objects.checkIndex(index, 1);
                return page;
            }

            /** Возвращает число страниц, доступных извлекателю. */
            @Override public int getCount() { return 1; }

            /** Предоставляет итератор только по выбранной странице. */
            @Override public Iterator<PDPage> iterator() { return List.of(page).iterator(); }
        };
    }

    /** Предоставляет одностраничное дерево для PDFTextStripper. */
    @Override public PDPageTree getPages() { return pages; }

    /** Предоставляет адресный доступ для Tabula. */
    @Override public PDPage getPage(int index) { return pages.get(index); }

    /** Ограничивает диапазон, доступный Tabula. */
    @Override public int getNumberOfPages() { return pages.getCount(); }
}
