package ru.javacraft.pdfmarkdown.model;

import org.apache.pdfbox.pdmodel.PDPage;

/** Размеры страницы после применения её поворота. */
public final class PageGeometry {
    /** Запрещает создание экземпляров геометрических утилит. */
    private PageGeometry() { }

    /** Возвращает видимую ширину CropBox с учётом поворота страницы. */
    public static float width(PDPage page) {
        return Math.floorMod(page.getRotation(), 180) == 0
                ? page.getCropBox().getWidth() : page.getCropBox().getHeight();
    }

    /** Возвращает видимую высоту CropBox с учётом поворота страницы. */
    public static float height(PDPage page) {
        return Math.floorMod(page.getRotation(), 180) == 0
                ? page.getCropBox().getHeight() : page.getCropBox().getWidth();
    }
}
