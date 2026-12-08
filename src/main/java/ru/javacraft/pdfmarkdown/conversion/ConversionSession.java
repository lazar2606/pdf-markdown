package ru.javacraft.pdfmarkdown.conversion;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import ru.javacraft.pdfmarkdown.ConversionOptions;
import ru.javacraft.pdfmarkdown.ConversionResult;
import ru.javacraft.pdfmarkdown.extraction.LineExtractor;
import ru.javacraft.pdfmarkdown.extraction.TextLayoutExtractor;
import ru.javacraft.pdfmarkdown.model.PageGeometry;
import ru.javacraft.pdfmarkdown.output.ConversionReportWriter;
import ru.javacraft.pdfmarkdown.output.RenderedAssets;
import ru.javacraft.pdfmarkdown.render.DocumentStructure;
import ru.javacraft.pdfmarkdown.ocr.OcrEngine;
import ru.javacraft.pdfmarkdown.ocr.OcrProcessor;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Владеет состоянием одного запуска, не разделяемым между конвертациями. */
public final class ConversionSession {
    private final PDDocument document;
    private final Path root;
    private final ConversionOptions options;
    private final DocumentStructure structure;
    private final TextLayoutExtractor extractor;
    private final RenderedAssets assets;
    private final OcrProcessor ocr;
    private final List<ConversionResult.Warning> warnings = new ArrayList<>();
    private int tableCount;

    /** Создаёт анализаторы и хранилище изображений для одного документа. */
    public ConversionSession(PDDocument document, Path root, ConversionOptions options, OcrEngine engine) throws IOException {
        this.document = document;
        this.root = root;
        this.options = options;
        structure = new DocumentStructure(document);
        extractor = new TextLayoutExtractor();
        assets = new RenderedAssets(root, document, options);
        ocr = new OcrProcessor(document, root, options, engine);
    }

    /** Анализирует структуру, записывает Markdown и завершает отчёт конвертации. */
    public ConversionResult convert() throws IOException {
        analyzeStructure();
        Path markdown = root.resolve("document.md");
        writeMarkdown(markdown);
        ConversionResult result = new ConversionResult(root, markdown, document.getNumberOfPages(),
                tableCount, assets.count(), warnings);
        Path report = ConversionReportWriter.write(result, options, ocr.decisions());
        assets.checkOutputSize(Files.size(markdown) + Files.size(report));
        return result;
    }

    /** Выполняет первый проход для определения шрифтов, заголовков и колонтитулов. */
    private void analyzeStructure() throws IOException {
        int number = 0;
        for (PDPage page : document.getPages()) {
            try {
                structure.observe(LineExtractor.textLines(extractor.extract(page)), ++number, PageGeometry.height(page));
            } finally { releasePage(); }
        }
        structure.finish();
    }

    /** Постранично записывает Markdown и контролирует размер текущего результата. */
    private void writeMarkdown(Path markdown) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(markdown, StandardCharsets.UTF_8)) {
            writer.write("<!-- Converted from PDF. Page anchors preserve source references. -->\n\n");
            int number = 0;
            for (PDPage page : document.getPages()) writePage(writer, markdown, page, ++number);
            if (!warnings.isEmpty()) writer.write("> Замечания к распознаванию: см. [отчёт конвертации](conversion-report.json).\n");
        }
    }

    /** Освобождает ресурсы страницы также при ошибке конвертации или превышении лимита вывода. */
    private void writePage(BufferedWriter writer, Path markdown, PDPage source, int number) throws IOException {
        try {
            PageConversion page = new PageConversion(document, source, number, options, structure, extractor, assets, warnings, ocr);
            writer.write(page.convert());
            tableCount += page.tableCount();
            writer.flush();
            assets.checkOutputSize(Files.size(markdown));
        } finally { releasePage(); }
    }

    /** Удаляет пиксельные буферы и XObject, сохраняя общие шрифты и небольшие данные структуры. */
    private void releasePage() {
        assets.releasePage();
        if (document.getResourceCache() instanceof PageResourceCache cache) cache.releasePage();
    }
}
