package ru.javacraft.pdfmarkdown.output;

import com.fasterxml.jackson.databind.ObjectMapper;
import ru.javacraft.pdfmarkdown.ConversionOptions;
import ru.javacraft.pdfmarkdown.ConversionResult;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ru.javacraft.pdfmarkdown.ocr.OcrProcessor.Decision;

public final class ConversionReportWriter {
    /** Запрещает создание экземпляров писателя отчёта. */
    private ConversionReportWriter() { }

    /** Записывает статистику, предупреждения и ограничения распознавания в JSON. */
    public static Path write(ConversionResult result, ConversionOptions options) throws IOException {
        return write(result, options, List.of());
    }

    /** Добавляет фактический выбор OCR отдельно для каждой обработанной страницы. */
    public static Path write(ConversionResult result, ConversionOptions options, List<Decision> decisions) throws IOException {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("pages", result.pages());
        report.put("tables", result.tables());
        report.put("images", result.images());
        report.put("warnings", result.warnings());
        report.put("ocr", options.ocr());
        report.put("ocrPages", decisions);
        report.put("notes", notes(options));
        Path path = result.directory().resolve("conversion-report.json");
        new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(path.toFile(), report);
        return path;
    }

    /** Описывает общие ограничения конвертации независимо от предупреждений страниц. */
    private static List<String> notes(ConversionOptions options) {
        return List.of("Структура PDF восстанавливается эвристически; проверьте сложные таблицы и порядок колонок.",
                options.ocr().enabled() ? "OCR включён для страниц без текстового слоя; языки: " + options.ocr().languages() + "."
                        : "OCR не выполняется. Снимки страниц сохраняют содержимое без текстового слоя.",
                "Изображения экспортируются в PNG в видимом виде с разрешением " + options.renderDpi() + " DPI."
                        + (options.ocr().bookLayout() || options.ocr().automatic()
                        ? " Контрольные снимки структурированных OCR-страниц: JPEG, качество 90%." : ""));
    }
}
