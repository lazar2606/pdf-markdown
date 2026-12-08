package ru.javacraft.pdfmarkdown.ocr;

import org.apache.pdfbox.pdmodel.PDDocument;
import ru.javacraft.pdfmarkdown.ConversionOptions;
import ru.javacraft.pdfmarkdown.model.Layout.Glyph;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import ru.javacraft.pdfmarkdown.output.OutputFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;
import ru.javacraft.pdfmarkdown.ocr.table.RasterTables;

/** Владеет временным PNG одной распознаваемой страницы. */
public final class OcrProcessor {
    private final PDDocument document;
    private final Path root;
    private final ConversionOptions options;
    private final OcrEngine engine;
    private final List<Decision> decisions = new ArrayList<>();

    /** Возвращает фактически применённые настройки страниц для отчёта конвертации. */
    public List<Decision> decisions() { return List.copyOf(decisions); }

    /** Сохраняет номер страницы, способ выбора и разрешённые настройки без исходных данных документа. */
    public record Decision(int page, String selection, OcrOptions settings, List<RasterTables.Orientation> tables,
                           int pageRotationDegrees) {
        /** Сохраняет неизменяемый снимок фактических коррекций таблиц. */
        public Decision { tables = List.copyOf(tables); }

        /** Сохраняет прежний конструктор отчёта для страниц без растровых таблиц. */
        public Decision(int page, String selection, OcrOptions settings) { this(page, selection, settings, List.of(), 0); }

        /** Сохраняет прежний конструктор отчёта с коррекциями отдельных таблиц. */
        public Decision(int page, String selection, OcrOptions settings, List<RasterTables.Orientation> tables) {
            this(page, selection, settings, tables, 0);
        }
    }

    /** Привязывает OCR к текущему документу и его временной папке конвертации. */
    public OcrProcessor(PDDocument document, Path root, ConversionOptions options, OcrEngine engine) {
        this.document = document;
        this.root = root;
        this.options = options;
        this.engine = engine;
    }

    /** Распознаёт страницу и удаляет вспомогательные файлы также при ошибке OCR. */
    public List<Glyph> recognize(int page) throws IOException {
        return recognizePage(page).glyphs();
    }

    /** Передаёт разметку страницы и удаляет временный PNG при любом исходе распознавания. */
    public OcrPage recognizePage(int page) throws IOException {
        Path work = Files.createTempDirectory(root, ".ocr-");
        try {
            Path image = work.resolve("page.png");
            int dpi = options.ocr().automatic() ? AutomaticOcr.dpi(document.getPage(page - 1)) : options.ocr().dpi();
            OcrPageRenderer.write(document, page, image, options, dpi);
            int rotation = PageOrientation.correct(document, page, image, options, dpi, engine);
            return recognizeImage(page, image, dpi, rotation);
        } finally {
            OutputFiles.deleteTree(work);
        }
    }

    /** Выбирает обработку страницы и при необходимости уточняет язык по результату первого прохода. */
    private OcrPage recognizeImage(int page, Path image, int dpi, int rotation) throws IOException {
        OcrOptions selected = options.ocr().automatic() ? AutomaticOcr.select(image, options.ocr(), dpi) : options.ocr();
        RasterTables.Result tables = RasterTables.recognize(image, selected, engine);
        OcrPage result = engine.recognizePage(image, selected);
        if (options.ocr().automatic() && AutomaticOcr.englishRetry(result, selected)) {
            OcrOptions english = new OcrOptions(true, "eng", selected.timeoutSeconds(), dpi,
                    selected.pageSegMode(), selected.denoise(), selected.bookLayout(), false, selected.tessdataDirectory());
            OcrPage retry = engine.recognizePage(image, english);
            if (!retry.lowConfidence() && !retry.glyphs().isEmpty()) {
                selected = english;
                result = retry;
            }
        }
        decisions.add(new Decision(page, options.ocr().automatic() ? "automatic" : "manual", selected, tables.orientations(), rotation));
        return result.withTables(tables.tables());
    }
}
