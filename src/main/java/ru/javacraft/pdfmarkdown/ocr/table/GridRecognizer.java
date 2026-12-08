package ru.javacraft.pdfmarkdown.ocr.table;

import ru.javacraft.pdfmarkdown.model.Layout.Box;
import ru.javacraft.pdfmarkdown.model.Layout.TableBlock;
import ru.javacraft.pdfmarkdown.ocr.OcrEngine;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage.Word;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Сравнивает четыре ориентации отдельной таблицы по достоверности и объёму распознанного текста. */
final class GridRecognizer {
    private final OcrEngine engine;
    private final OcrOptions options;

    /** Использует тот же движок и модели, что и остальная страница. */
    GridRecognizer(OcrEngine engine, OcrOptions requested) {
        this.engine = engine;
        options = new OcrOptions(true, requested.languages(), requested.timeoutSeconds(), requested.dpi(),
                6, requested.denoise(), false, false, requested.tessdataDirectory());
    }

    /** Возвращает только достоверную таблицу; неподтверждённая область остаётся исходному OCR. */
    Recognition recognize(BufferedImage source, RasterGrid grid, Path work, int index) throws IOException {
        GridImage image = new GridImage(source, grid, options.dpi());
        try {
            Candidate best = best(image, work, index);
            if (best == null || words(best.page()).size() < 4 || best.score() < 200 || confidence(best.page()) < 60) return null;
            String markdown = GridCells.markdown(best.page(), image, best.turn(), options.dpi(), new GridCellReader(engine, options, work));
            int rows = image.boundaries(best.turn(), false).size() - 1;
            int columns = image.boundaries(best.turn(), true).size() - 1;
            Box box = grid.box(options.dpi());
            return new Recognition(new TableBlock(box, markdown, false),
                    new RasterTables.Orientation(box, best.turn() * 90, rows, columns, confidence(best.page()), options));
        } finally { image.close(); }
    }

    /** Не угадывает ориентацию по форме рамки: выполняет OCR всех четырёх точных поворотов. */
    private Candidate best(GridImage image, Path work, int index) throws IOException {
        Candidate best = null;
        for (int turn = 0; turn < 4; turn++) {
            BufferedImage rotated = image.rotated(turn);
            Path path = work.resolve("table-" + index + "-" + turn + ".png");
            try { if (!ImageIO.write(rotated, "png", path.toFile())) throw new IOException("PNG encoder unavailable"); }
            finally { rotated.flush(); }
            OcrPage page = engine.recognizeRegion(path, options);
            Candidate candidate = new Candidate(turn, page, score(page));
            if (best == null || candidate.score() > best.score()) best = candidate;
        }
        return best;
    }

    /** Предпочитает много достоверных букв и цифр нескольким случайным коротким словам. */
    private static double score(OcrPage page) {
        return words(page).stream().mapToDouble(word -> Math.max(0, word.confidence() - 40)
                * word.text().codePoints().filter(Character::isLetterOrDigit).count()).sum();
    }

    /** Возвращает оценку движка, взвешенную длиной слова; это не вероятность правильности таблицы. */
    private static double confidence(OcrPage page) {
        List<Word> words = words(page);
        double length = words.stream().mapToInt(word -> word.text().length()).sum();
        return length == 0 ? 0 : words.stream().mapToDouble(word -> word.confidence() * word.text().length()).sum() / length;
    }

    /** Получает слова с исходными оценками до перехода к общему представлению символов. */
    private static List<Word> words(OcrPage page) {
        return page.paragraphs().stream().flatMap(paragraph -> paragraph.words().stream()).toList();
    }

    private record Candidate(int turn, OcrPage page, double score) { }
    record Recognition(TableBlock table, RasterTables.Orientation orientation) { }
}
