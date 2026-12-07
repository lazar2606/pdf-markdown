package ru.javacraft.pdfmarkdown.extraction;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import static ru.javacraft.pdfmarkdown.model.Layout.*;

/** Извлекает символы вместе с геометрией и начертанием шрифта. */
public final class TextLayoutExtractor extends PDFTextStripper {
    private final List<Glyph> glyphs = new ArrayList<>();
    private PDRectangle crop;

    /** Включает сортировку текста и подавление дублирующихся символов. */
    public TextLayoutExtractor() throws IOException {
        setSortByPosition(true);
        setSuppressDuplicateOverlappingText(true);
    }

    /** Извлекает символы одной страницы без накопления данных других страниц. */
    public List<Glyph> extract(PDDocument document, int page) throws IOException {
        if (page < 1 || page > document.getNumberOfPages()) return List.of();
        return extract(document.getPage(page - 1));
    }

    /** Извлекает символы выбранной страницы, обходя только её содержимое. */
    public List<Glyph> extract(PDPage page) throws IOException {
        glyphs.clear();
        setStartPage(1);
        setEndPage(1);
        try (SinglePageDocument document = new SinglePageDocument(page)) {
            writeText(document, Writer.nullWriter());
        }
        return List.copyOf(glyphs);
    }

    /** Запоминает видимую область до чтения текстовых операторов. */
    @Override protected void startPage(PDPage page) throws IOException {
        super.startPage(page);
        crop = page.getCropBox();
    }

    /** Перехватывает только видимые символы до преобразования в обычные строки. */
    @Override protected void writeString(String ignored, List<TextPosition> positions) {
        for (TextPosition position : positions) {
            if (intersectsCrop(position, crop)) glyphs.add(toGlyph(position));
        }
    }

    /** Сравнивает координаты PDFBox и размеры CropBox в системе координат текста. */
    private static boolean intersectsCrop(TextPosition position, PDRectangle crop) {
        boolean vertical = position.getDir() % 180 != 0;
        float width = vertical ? crop.getHeight() : crop.getWidth();
        float height = vertical ? crop.getWidth() : crop.getHeight();
        float x = position.getXDirAdj(), y = position.getYDirAdj();
        return x < width && x + position.getWidthDirAdj() > 0
                && y > 0 && y - position.getHeightDir() < height;
    }

    /** Преобразует символ в координаты видимой страницы и признаки шрифта. */
    private Glyph toGlyph(TextPosition position) {
        String font = position.getFont().getName().toLowerCase(Locale.ROOT);
        float height = Math.max(1, position.getHeightDir());
        Box box = new Box(position.getX(), position.getY() - height,
                position.getX() + position.getWidth(), position.getY());
        return new Glyph(position.getUnicode(), box, position.getFontSizeInPt(), position.getWidthOfSpace(),
                font.contains("bold") || font.contains("black"), font.contains("italic") || font.contains("oblique"),
                font.contains("courier") || font.contains("mono") || font.contains("consolas"));
    }
}
