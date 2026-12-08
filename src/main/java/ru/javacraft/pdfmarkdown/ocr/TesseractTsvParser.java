package ru.javacraft.pdfmarkdown.ocr;

import ru.javacraft.pdfmarkdown.ConversionException;
import ru.javacraft.pdfmarkdown.model.Layout.Box;
import ru.javacraft.pdfmarkdown.model.Layout.Glyph;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static ru.javacraft.pdfmarkdown.ConversionException.Reason.OCR_FAILED;

/** Переводит слова TSV в геометрию, пригодную для общего конвейера Markdown. */
public final class TesseractTsvParser {
    public static final String HEADER = "level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\tleft\ttop\twidth\theight\tconf\ttext\n";
    private final Map<String, Box> lines = new HashMap<>();
    private final List<Glyph> glyphs = new ArrayList<>();
    private final float scale;
    private final boolean sparse;
    private int words;
    private int confidentWords;

    /** Запоминает коэффициент преобразования пикселей OCR в PDF-пункты. */
    private TesseractTsvParser(int dpi, boolean sparse) {
        scale = 72f / dpi;
        this.sparse = sparse;
    }

    /** Разбирает ограниченный по размеру UTF-8-результат Tesseract. */
    public static List<Glyph> parse(Path path, int dpi) throws IOException {
        if (!Files.isRegularFile(path) || Files.size(path) > 4L * 1024 * 1024) {
            throw new ConversionException(OCR_FAILED, "OCR TSV output is missing or exceeds 4 MiB");
        }
        return parse(Files.readString(path, StandardCharsets.UTF_8), dpi);
    }

    /** Разбирает ограниченную UTF-8-строку из нативного API без промежуточного TSV-файла. */
    public static List<Glyph> parse(String tsv, int dpi) throws IOException {
        return List.copyOf(read(tsv, dpi, false).glyphs);
    }

    /** Оценивает надёжность поиска разрозненных слов отдельно от разметки книжной страницы. */
    static OcrPage parseSparsePage(String tsv, int dpi) throws IOException {
        TesseractTsvParser result = read(tsv, dpi, true);
        boolean lowConfidence = result.words > 0 && result.confidentWords * 2 < result.words;
        return new OcrPage(result.glyphs, List.of(), List.of(), List.of(), lowConfidence);
    }

    /** Проверяет размер и формат общего протокола для обоих вариантов распознавания. */
    private static TesseractTsvParser read(String tsv, int dpi, boolean sparse) throws IOException {
        if (tsv.length() > 4 * 1024 * 1024 || tsv.getBytes(StandardCharsets.UTF_8).length > 4 * 1024 * 1024) {
            throw new ConversionException(OCR_FAILED, "OCR TSV output exceeds 4 MiB");
        }
        List<String> rows = tsv.lines().toList();
        if (rows.isEmpty() || !rows.get(0).startsWith("level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\t")) {
            throw new ConversionException(OCR_FAILED, "Invalid OCR TSV header");
        }
        TesseractTsvParser parser = new TesseractTsvParser(dpi, sparse);
        for (String row : rows.subList(1, rows.size())) parser.append(row);
        return parser;
    }

    /** Учитывает границы строк и добавляет только непустые слова TSV. */
    private void append(String row) throws ConversionException {
        if (row.isBlank()) return;
        String[] fields = row.split("\t", 12);
        if (fields.length != 12) throw new ConversionException(OCR_FAILED, "Invalid OCR TSV row");
        try {
            String key = String.join(":", fields[1], fields[2], fields[3], fields[4]);
            if (fields[0].equals("4")) lines.put(key, box(fields));
            if (fields[0].equals("5") && !fields[11].isBlank()) addWord(fields, key);
        } catch (IllegalArgumentException error) {
            throw new ConversionException(OCR_FAILED, "Invalid OCR word data", error);
        }
    }

    /** Сохраняет разделение слов TSV независимо от малого зазора и выравнивает базовую линию. */
    private void addWord(String[] fields, String key) {
        Box word = box(fields);
        if (word.width() <= 0 || word.height() <= 0) return;
        if (sparse && !acceptConfidence(fields[10])) return;
        Box line = lines.getOrDefault(key, word);
        Box aligned = new Box(word.left(), line.top(), word.right(), line.bottom());
        float size = Math.max(1, aligned.height() * 1.2f);
        glyphs.add(new Glyph(fields[11].strip() + " ", aligned, size, size * .33f, false, false, false));
    }

    /** Учитывает все слова при оценке страницы, но оставляет только слова с достаточной достоверностью. */
    private boolean acceptConfidence(String value) {
        float confidence = Float.parseFloat(value);
        if (!Float.isFinite(confidence) || confidence < 0 || confidence > 100) {
            throw new IllegalArgumentException("Invalid OCR confidence");
        }
        words++;
        if (confidence >= 50) confidentWords++;
        return confidence >= 35;
    }

    /** Проверяет прямоугольник распознавания и переводит его в PDF-пункты. */
    private Box box(String[] fields) {
        float left = coordinate(fields[6]);
        float top = coordinate(fields[7]);
        float width = coordinate(fields[8]);
        float height = coordinate(fields[9]);
        return new Box(left, top, left + width, top + height);
    }

    /** Отбрасывает отрицательные и нечисловые координаты внешней программы. */
    private float coordinate(String value) {
        float number = Float.parseFloat(value);
        if (!Float.isFinite(number) || number < 0 || number > 1_000_000) throw new IllegalArgumentException("Invalid OCR coordinate");
        return number * scale;
    }
}
