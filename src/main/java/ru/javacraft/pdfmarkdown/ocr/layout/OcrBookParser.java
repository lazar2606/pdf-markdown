package ru.javacraft.pdfmarkdown.ocr.layout;

import ru.javacraft.pdfmarkdown.ConversionException;
import ru.javacraft.pdfmarkdown.model.Layout.Box;
import ru.javacraft.pdfmarkdown.model.Layout.Glyph;
import ru.javacraft.pdfmarkdown.ocr.TesseractTsvParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.*;
import static ru.javacraft.pdfmarkdown.ConversionException.Reason.OCR_FAILED;

/** Сохраняет абзацы и строки TSV, исключая текст внутри изображений и боковые колонтитулы. */
public final class OcrBookParser {
    private final float scale;
    private final OcrRegions regions;
    private final Map<String, Map<String, List<Word>>> paragraphs = new LinkedHashMap<>();
    private float width;
    private float height;
    private final boolean region;

    /** Привязывает координаты TSV к PDF и найденным графическим регионам. */
    private OcrBookParser(int dpi, OcrRegions regions, boolean region) {
        this.scale = 72f / dpi;
        this.regions = regions;
        this.region = region;
    }

    /** Проверяет протокол и возвращает независимую от OCR-процесса книжную разметку. */
    public static OcrPage parse(String tsv, int dpi, OcrRegions regions) throws IOException {
        return parse(tsv, dpi, regions, false);
    }

    /** Для табличной области сохраняет десятичные числа и все слова, не применяя книжные фильтры. */
    public static OcrPage parse(String tsv, int dpi, OcrRegions regions, boolean region) throws IOException {
        TesseractTsvParser.parse(tsv, dpi);
        OcrBookParser parser = new OcrBookParser(dpi, regions, region);
        try {
            for (String row : tsv.lines().skip(1).toList()) parser.append(row);
            List<Paragraph> paragraphs = parser.paragraphs();
            List<Glyph> glyphs = paragraphs.stream().flatMap(p -> p.words().stream()).map(Word::glyph).toList();
            return new OcrPage(glyphs, paragraphs, regions.pictures());
        } catch (IllegalArgumentException error) {
            throw new ConversionException(OCR_FAILED, "Invalid book OCR layout", error);
        }
    }

    /** Группирует слова по исходным идентификаторам блока, абзаца и строки Tesseract. */
    private void append(String row) {
        if (row.isBlank()) return;
        String[] fields = row.split("\t", 12);
        if (fields[0].equals("1")) {
            width = Float.parseFloat(fields[8]) * scale;
            height = Float.parseFloat(fields[9]) * scale;
        }
        if (!fields[0].equals("5") || fields[11].isBlank()) return;
        Word word = word(fields);
        if (word.box().width() <= 0 || word.box().height() <= 0 || excluded(word.box())) return;
        paragraphs.computeIfAbsent(fields[2] + ":" + fields[3], key -> new LinkedHashMap<>())
                .computeIfAbsent(fields[4], key -> new ArrayList<>()).add(word);
    }

    /** Читает достоверность и координаты уже проверенной строки TSV. */
    private Word word(String[] fields) {
        float left = Float.parseFloat(fields[6]) * scale;
        float top = Float.parseFloat(fields[7]) * scale;
        Box box = new Box(left, top, left + Float.parseFloat(fields[8]) * scale, top + Float.parseFloat(fields[9]) * scale);
        float confidence = Float.parseFloat(fields[10]);
        if (!Float.isFinite(confidence) || confidence < 0 || confidence > 100) throw new IllegalArgumentException("Invalid OCR confidence");
        return new Word(fields[11].strip(), box, confidence);
    }

    /** Проверяет центр слова, чтобы не захватывать подписи рядом с фотографией. */
    private boolean excluded(Box box) {
        return regions.excluded().stream().anyMatch(region -> region.contains(
                (box.left() + box.right()) / 2, (box.top() + box.bottom()) / 2));
    }

    /** Убирает пустые строки и блоки с преимущественно недостоверным распознаванием. */
    private List<Paragraph> paragraphs() {
        List<Paragraph> result = new ArrayList<>();
        for (Map<String, List<Word>> paragraph : paragraphs.values()) {
            List<TextLine> lines = paragraph.values().stream().map(this::line).filter(line -> !line.words().isEmpty()).toList();
            if (lines.isEmpty()) continue;
            Paragraph value = new Paragraph(lines);
            if (region || hasReadableText(value.words())) result.add(value);
        }
        return List.copyOf(result);
    }

    /** Сохраняет отдельные колонки чисел, отбрасывая блоки из одних случайных знаков. */
    private boolean hasReadableText(List<Word> words) {
        double confidence = words.stream().mapToDouble(Word::confidence).average().orElse(0);
        long letters = words.stream().flatMapToInt(word -> word.text().codePoints()).filter(Character::isLetter).count();
        return confidence >= 35 && (letters >= 2 || words.stream()
                .anyMatch(word -> word.confidence() >= 35 && OcrNumbers.isValue(word.text())));
    }

    /** Удаляет отдельно стоящий номер страницы, сохраняя номер главы рядом с её названием. */
    private TextLine line(List<Word> words) {
        if (region) return new TextLine(words);
        return new TextLine(words.stream().filter(word -> !marginalToken(word, words)).toList());
    }

    /** Отличает краевые номера и значки от слов заголовка по положению, достоверности и соседям. */
    private boolean marginalToken(Word word, List<Word> words) {
        Box box = word.box();
        boolean number = word.text().matches("\\d{1,3}") && (box.top() < height * .15f || box.bottom() > height * .9f);
        boolean icon = box.top() < height * .25f && word.confidence() < 65
                && word.text().length() <= 3 && word.text().codePoints().filter(Character::isLetter).count() <= 1;
        if (!number && !icon) return false;
        if (words.size() > 1 && box.left() > width * .2f && box.right() < width * .8f) return false;
        return words.stream().filter(other -> other != word).noneMatch(other ->
                Math.max(other.box().left() - box.right(), box.left() - other.box().right()) < box.height() * 1.5f);
    }

}
