package ru.javacraft.pdfmarkdown.extraction;

import org.apache.pdfbox.pdmodel.PDDocument;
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

    /** Включает сортировку текста и подавление дублирующихся символов. */
    public TextLayoutExtractor() throws IOException {
        setSortByPosition(true);
        setSuppressDuplicateOverlappingText(true);
    }

    /** Извлекает символы одной страницы без накопления данных других страниц. */
    public List<Glyph> extract(PDDocument document, int page) throws IOException {
        glyphs.clear();
        setStartPage(page);
        setEndPage(page);
        writeText(document, Writer.nullWriter());
        return List.copyOf(glyphs);
    }

    /** Перехватывает текст PDFBox до его преобразования в обычные строки. */
    @Override protected void writeString(String ignored, List<TextPosition> positions) {
        for (TextPosition position : positions) glyphs.add(toGlyph(position));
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
