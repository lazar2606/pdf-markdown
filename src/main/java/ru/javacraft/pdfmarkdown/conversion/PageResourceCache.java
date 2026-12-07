package ru.javacraft.pdfmarkdown.conversion;

import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.pdmodel.DefaultResourceCache;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import java.util.HashMap;
import java.util.Map;

/** Переиспользует XObject внутри страницы и освобождает их декодированные изображения между страницами. */
final class PageResourceCache extends DefaultResourceCache {
    private final Map<COSObject, PDXObject> objects = new HashMap<>();

    /** Сохраняет общий кеш шрифтов PDFBox, отделяя от него тяжёлые объекты страниц. */
    PageResourceCache() { }

    /** Возвращает изображение или форму, уже использованные на текущей странице. */
    @Override public PDXObject getXObject(COSObject object) { return objects.get(object); }

    /** Не переносит изображения в общий мягкий кеш PDFBox на время жизни всего документа. */
    @Override public void put(COSObject object, PDXObject value) { objects.put(object, value); }

    /** Убирает ссылки на изображения и формы завершённой страницы без очистки общего кеша шрифтов. */
    void releasePage() { objects.clear(); }
}
