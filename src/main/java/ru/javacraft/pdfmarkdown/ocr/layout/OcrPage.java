package ru.javacraft.pdfmarkdown.ocr.layout;

import ru.javacraft.pdfmarkdown.model.Layout.Box;
import ru.javacraft.pdfmarkdown.model.Layout.Glyph;
import ru.javacraft.pdfmarkdown.model.Layout.TableBlock;
import java.util.List;
import java.util.ArrayList;

/** Содержит распознанный текст и независимую от нативной памяти разметку страницы. */
public record OcrPage(List<Glyph> glyphs, List<Paragraph> paragraphs, List<Box> pictures, List<TableBlock> tables,
                      boolean lowConfidence) {
    /** Защищает результаты от изменений после освобождения нативного движка. */
    public OcrPage {
        glyphs = List.copyOf(glyphs);
        paragraphs = List.copyOf(paragraphs);
        pictures = List.copyOf(pictures);
        tables = List.copyOf(tables);
    }

    /** Сохраняет совместимость движков, которые не возвращают растровые таблицы. */
    public OcrPage(List<Glyph> glyphs, List<Paragraph> paragraphs, List<Box> pictures) {
        this(glyphs, paragraphs, pictures, List.of());
    }

    /** Сохраняет прежний конструктор для результатов без отдельной оценки страницы. */
    public OcrPage(List<Glyph> glyphs, List<Paragraph> paragraphs, List<Box> pictures, List<TableBlock> tables) {
        this(glyphs, paragraphs, pictures, tables, false);
    }

    /** Добавляет подтверждённые таблицы после распознавания текста вне их областей. */
    public OcrPage withTables(List<TableBlock> values) { return new OcrPage(glyphs, paragraphs, pictures, values, lowConfidence); }

    /** Оборачивает результат движка, который возвращает только слова и координаты. */
    public static OcrPage text(List<Glyph> glyphs) { return new OcrPage(glyphs, List.of(), List.of()); }

    /** Определяет страницу оглавления по явно распознанному самостоятельному заголовку. */
    public boolean isContents() { return paragraphs.stream().flatMap(p -> p.lines().stream()).anyMatch(OcrPage::contentsLine); }

    /** Сохраняет заголовок из первого прохода, если разметка оглавления единым блоком его пропустила. */
    public OcrPage withContentsHeading(OcrPage source) {
        if (isContents()) return this;
        List<TextLine> headings = source.paragraphs().stream().flatMap(p -> p.lines().stream()).filter(OcrPage::contentsLine).toList();
        List<Paragraph> merged = new ArrayList<>();
        List<Glyph> words = new ArrayList<>(glyphs);
        for (TextLine heading : headings) {
            merged.add(new Paragraph(List.of(heading)));
            heading.words().stream().map(Word::glyph).forEach(words::add);
        }
        merged.addAll(paragraphs);
        return new OcrPage(words, merged, pictures, tables, lowConfidence);
    }

    /** Не принимает упоминание содержания в обычном предложении за оглавление. */
    private static boolean contentsLine(TextLine line) { return line.text().matches("(?iu)^(оглавление|содержание)$"); }

    public record Word(String text, Box box, float confidence) {
        /** Предоставляет совместимую геометрию слова для общего API. */
        public Glyph glyph() {
            float size = Math.max(1, box.height() * 1.2f);
            return new Glyph(text + " ", box, size, size * .33f, false, false, false);
        }
    }

    public record TextLine(List<Word> words) {
        /** Фиксирует слова одной строки в порядке, установленном OCR. */
        public TextLine { words = List.copyOf(words); }

        /** Возвращает текст, сохраняя распознанные границы слов. */
        public String text() { return String.join(" ", words.stream().map(Word::text).toList()); }

        /** Возвращает область реальных слов после исключения колонтитулов. */
        public Box box() { return words.stream().map(Word::box).reduce(Box::union).orElseThrow(); }

        /** Оценивает высоту шрифта по медиане высот слов, а не по межстрочным промежуткам. */
        public float height() {
            List<Float> heights = words.stream().map(word -> word.box().height()).sorted().toList();
            return heights.get(heights.size() / 2);
        }
    }

    public record Paragraph(List<TextLine> lines) {
        /** Сохраняет границы абзаца из структуры OCR. */
        public Paragraph { lines = List.copyOf(lines); }

        /** Возвращает область абзаца для порядка чтения и размещения иллюстраций. */
        public Box box() { return lines.stream().map(TextLine::box).reduce(Box::union).orElseThrow(); }

        /** Возвращает слова абзаца для оценки достоверности распознавания. */
        public List<Word> words() { return lines.stream().flatMap(line -> line.words().stream()).toList(); }

        /** Определяет типичную высоту строки абзаца. */
        public float height() {
            List<Float> heights = lines.stream().map(TextLine::height).sorted().toList();
            return heights.get(heights.size() / 2);
        }
    }
}
