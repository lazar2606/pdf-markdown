package ru.javacraft.pdfmarkdown;

import org.apache.pdfbox.pdmodel.PDDocument;
import ru.javacraft.pdfmarkdown.conversion.ConversionSession;
import ru.javacraft.pdfmarkdown.conversion.PdfDocumentLoader;
import ru.javacraft.pdfmarkdown.output.ConversionWorkspace;
import ru.javacraft.pdfmarkdown.ocr.OcrEngine;
import ru.javacraft.pdfmarkdown.ocr.TesseractOcrEngine;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Objects;
import static ru.javacraft.pdfmarkdown.ConversionException.Reason.LIMIT_EXCEEDED;

/** Stateless Java API: publishes a new directory only after all outputs are complete. */
public final class PdfMarkdownConverter {
    private final OcrEngine ocrEngine;

    /** Создаёт конвертер без состояния, пригодный для повторного использования. */
    public PdfMarkdownConverter() { this(new TesseractOcrEngine()); }

    /** Позволяет подставить OCR-движок без изменения конвейера конвертации. */
    public PdfMarkdownConverter(OcrEngine engine) { ocrEngine = Objects.requireNonNull(engine); }

    /** Конвертирует PDF с настройками и лимитами по умолчанию. */
    public ConversionResult convert(Path input, Path output) throws IOException {
        return convert(input, output, ConversionOptions.defaults());
    }

    /** Выполняет конвертацию и публикует результат только после успешной записи всех файлов. */
    public ConversionResult convert(Path input, Path output, ConversionOptions options) throws IOException {
        validateInput(input, Objects.requireNonNull(options));
        try (ConversionWorkspace workspace = ConversionWorkspace.create(output);
             PDDocument document = PdfDocumentLoader.load(input, options)) {
            PdfDocumentLoader.validate(document, options);
            ConversionResult result = new ConversionSession(document, workspace.directory(), options, ocrEngine).convert();
            return workspace.publish(result);
        }
    }

    /** Проверяет наличие исходного файла и его размер до открытия PDF. */
    private void validateInput(Path input, ConversionOptions options) throws IOException {
        if (!Files.isRegularFile(input)) throw new NoSuchFileException(input.toString());
        if (Files.size(input) > options.maxInputBytes()) {
            throw new ConversionException(LIMIT_EXCEEDED, "PDF exceeds input size limit");
        }
    }
}
