package ru.javacraft.pdfmarkdown.conversion;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import ru.javacraft.pdfmarkdown.ConversionOptions;
import ru.javacraft.pdfmarkdown.ConversionResult.Warning;
import ru.javacraft.pdfmarkdown.extraction.*;
import ru.javacraft.pdfmarkdown.model.PageGeometry;
import ru.javacraft.pdfmarkdown.output.RenderedAssets;
import ru.javacraft.pdfmarkdown.render.DocumentRenderer;
import ru.javacraft.pdfmarkdown.render.DocumentStructure;
import ru.javacraft.pdfmarkdown.ocr.OcrProcessor;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrTables;
import ru.javacraft.pdfmarkdown.render.OcrBookRenderer;
import java.io.IOException;
import java.util.*;
import static ru.javacraft.pdfmarkdown.model.Layout.*;

/** Восстанавливает блоки и предупреждения одной страницы. */
final class PageConversion {
    private final PDDocument document;
    private final int number;
    private final PDPage page;
    private final ConversionOptions options;
    private final DocumentStructure structure;
    private final TextLayoutExtractor extractor;
    private final RenderedAssets assets;
    private final List<Warning> warnings;
    private final OcrProcessor ocr;
    private boolean ocrApplied;
    private boolean unconfirmedGrid;
    private OcrPage recognizedPage;
    private final List<Block> blocks = new ArrayList<>();
    private final Map<Box, Line> lineByBox = new HashMap<>();
    private List<TableBlock> tables = List.of();
    private PageGraphics graphics;

    /** Привязывает обработку страницы к ресурсам текущей конвертации. */
    PageConversion(PDDocument document, PDPage page, int number, ConversionOptions options, DocumentStructure structure,
                   TextLayoutExtractor extractor, RenderedAssets assets, List<Warning> warnings, OcrProcessor ocr) {
        this.document = document;
        this.number = number;
        this.page = page;
        this.options = options;
        this.structure = structure;
        this.extractor = extractor;
        this.assets = assets;
        this.warnings = warnings;
        this.ocr = ocr;
    }

    /** Извлекает содержимое страницы и возвращает её окончательный Markdown. */
    String convert() throws IOException {
        List<Glyph> glyphs = extractGlyphs();
        List<Line> lines = LineExtractor.lines(glyphs);
        graphics = new PageGraphics(page);
        graphics.processPage(page);
        List<Link> links = LinkExtractor.links(document, page);
        tables = extractTables(lines, links);
        if (ocrApplied && (!recognizedPage.paragraphs().isEmpty() || !recognizedPage.tables().isEmpty())) return structuredMarkdown();
        addText(glyphs);
        addTables();
        boolean hasText = glyphs.stream().anyMatch(glyph -> !glyph.text().isBlank());
        addImages(hasText);
        String markdown = new DocumentRenderer(structure, links, !ocrApplied).render(blocks, lineByBox);
        return pageHeader() + markdown + preview(hasText);
    }

    /** Совмещает абзацы, иллюстрации и таблицы, не выдавая оглавление за таблицу. */
    private String structuredMarkdown() throws IOException {
        tables = OcrTables.select(recognizedPage, tables, options.detectBorderlessTables());
        warnAboutTables();
        return pageHeader() + new OcrBookRenderer(assets).render(number, recognizedPage,
                PageGeometry.width(page), PageGeometry.height(page), tables);
    }

    /** Сохраняет стабильный якорь независимо от выбранного способа форматирования. */
    private String pageHeader() { return "<a id=\"page-" + number + "\"></a>\n\n<!-- Page " + number + " -->\n\n"; }

    /** Возвращает число таблиц для общей статистики документа. */
    int tableCount() { return tables.size(); }

    /** Запускает OCR только при отсутствии текстового слоя и включённом переключателе. */
    private List<Glyph> extractGlyphs() throws IOException {
        List<Glyph> original = extractor.extract(page);
        if (!options.ocr().enabled() || original.stream().anyMatch(glyph -> !glyph.text().isBlank())) return original;
        recognizedPage = ocr.recognizePage(number);
        if (recognizedPage.lowConfidence()) {
            warn("OCR_LOW_CONFIDENCE", "Tesseract распознал текст с низкой достоверностью; сверьтесь с исходным сканом.");
            recognizedPage = new OcrPage(List.of(), List.of(), recognizedPage.pictures(), recognizedPage.tables(), true);
        }
        List<Glyph> recognized = recognizedPage.glyphs();
        ocrApplied = !recognizedPage.tables().isEmpty() || recognized.stream().anyMatch(glyph -> !glyph.text().isBlank());
        if (ocrApplied) warn("OCR_APPLIED", "Текст распознан Tesseract; проверьте его по исходному скану.");
        else if (!recognizedPage.lowConfidence()) warn("OCR_EMPTY", "OCR не обнаружил текст: страница сохранена изображением.");
        return recognized;
    }

    /** Сохраняет текст и предупреждение, если анализ таблиц завершился ошибкой. */
    private List<TableBlock> extractTables(List<Line> lines, List<Link> links) {
        try {
            TableExtractor.Result result = new TableExtractor().extract(graphics, lines, links, options.detectBorderlessTables());
            unconfirmedGrid = result.unconfirmedGrid();
            return result.tables();
        } catch (RuntimeException error) {
            warn("TABLE_DETECTION_FAILED", "Таблицы оставлены как текст; добавлен снимок страницы.");
            return List.of();
        }
    }

    /** Добавляет текст вне колонтитулов и ячеек уже извлечённых таблиц. */
    private void addText(List<Glyph> glyphs) {
        List<Glyph> outside = glyphs.stream().filter(this::outsideTables).toList();
        for (Line line : LineExtractor.textLines(outside)) {
            if (options.removeRepeatedMargins() && structure.isRepeatedMargin(line, PageGeometry.height(page))) continue;
            blocks.add(new Block(line.box(), "", Kind.LINE));
            lineByBox.put(line.box(), line);
        }
    }

    /** Проверяет центр символа, чтобы не потерять текст рядом с границей таблицы. */
    private boolean outsideTables(Glyph glyph) {
        return tables.stream().noneMatch(table -> table.box().containsCenter(glyph.box()));
    }

    /** Добавляет готовые таблицы и предупреждает о неоднозначной структуре ячеек. */
    private void addTables() {
        for (TableBlock table : tables) blocks.add(new Block(table.box(), table.markdown(), Kind.TABLE));
        warnAboutTables();
    }

    /** Отмечает таблицы, которым нужна сверка с исходной страницей. */
    private void warnAboutTables() {
        if (unconfirmedGrid || tables.stream().anyMatch(TableBlock::needsReview)) {
            warn("TABLE_LAYOUT_REVIEW", "Проверьте структуру и значения таблицы по снимку страницы.");
        }
    }

    /** Экспортирует иллюстрации или заменяет страницу без текстового слоя снимком. */
    private void addImages(boolean hasText) throws IOException {
        if (ocrApplied) return;
        if (!hasText) {
            addScan();
            return;
        }
        for (Box image : ImageRegions.merge(graphics.images())) {
            String file = assets.image(number, image);
            if (file != null) blocks.add(new Block(image, "![Иллюстрация, страница " + number + "](" + file + ")", Kind.IMAGE));
        }
    }

    /** Сохраняет скан целиком и объясняет отсутствие редактируемого текста. */
    private void addScan() throws IOException {
        String file = assets.page(number);
        blocks.clear();
        Box box = new Box(0, 0, PageGeometry.width(page), PageGeometry.height(page));
        blocks.add(new Block(box, "![Страница " + number + "](" + file + ")", Kind.IMAGE));
        warn("NO_TEXT_LAYER", "Нет текстового слоя: страница сохранена изображением. Для поиска и редактирования текста нужен OCR.");
    }

    /** Добавляет ссылку на оригинальную компоновку при неоднозначных таблицах или графике. */
    private String preview(boolean hasText) throws IOException {
        if (ocrApplied) return "[Исходный скан страницы " + number + "](" + assets.page(number) + ")\n\n";
        boolean tableFailure = warnings.stream().anyMatch(w -> w.page() == number && w.code().equals("TABLE_DETECTION_FAILED"));
        boolean review = unconfirmedGrid || tables.stream().anyMatch(TableBlock::needsReview);
        if (!hasText || !(hasVectors() || tableFailure || review)) return "";
        String file = assets.page(number);
        warn("PAGE_PREVIEW", "Векторная графика или сложная компоновка сохранена отдельным снимком страницы.");
        return "[Графика и исходная компоновка страницы " + number + "](" + file + ")\n\n";
    }

    /** Проверяет наличие векторных контуров вне таблиц и растровых иллюстраций. */
    private boolean hasVectors() {
        List<Box> tableBoxes = tables.stream().map(TableBlock::box).toList();
        return graphics.paths().stream().anyMatch(box -> !insideAny(box, tableBoxes) && !insideAny(box, graphics.images()));
    }

    /** Проверяет полное включение области хотя бы в один контейнер. */
    private boolean insideAny(Box box, List<Box> containers) {
        return containers.stream().anyMatch(container -> container.contains(box));
    }

    /** Добавляет замечание с номером исходной страницы. */
    private void warn(String code, String message) { warnings.add(new Warning(number, code, message)); }
}
