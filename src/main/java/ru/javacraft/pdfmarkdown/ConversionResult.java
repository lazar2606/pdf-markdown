package ru.javacraft.pdfmarkdown;

import java.nio.file.Path;
import java.util.List;

public record ConversionResult(Path directory, Path markdown, int pages, int tables, int images,
                               List<Warning> warnings) {
    /** Защищает список предупреждений от изменений после завершения конвертации. */
    public ConversionResult { warnings = List.copyOf(warnings); }
    public record Warning(int page, String code, String message) { }
}
