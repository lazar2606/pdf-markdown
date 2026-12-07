package ru.javacraft.pdfmarkdown.conversion;

import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import ru.javacraft.pdfmarkdown.ConversionException;
import ru.javacraft.pdfmarkdown.ConversionOptions;
import java.io.IOException;
import java.nio.file.Path;
import static ru.javacraft.pdfmarkdown.ConversionException.Reason.*;

public final class PdfDocumentLoader {
    /** Запрещает создание экземпляров загрузчика документов. */
    private PdfDocumentLoader() { }

    /** Открывает PDF с дисковым кешем и переводит ошибки разбора в ошибки конвертации. */
    public static PDDocument load(Path input, ConversionOptions options) throws IOException {
        try {
            PDDocument document = PDDocument.load(input.toFile(), options.password(), MemoryUsageSetting.setupTempFileOnly());
            document.setResourceCache(new PageResourceCache());
            return document;
        } catch (InvalidPasswordException error) {
            throw new ConversionException(PASSWORD_REQUIRED, "PDF password is missing or incorrect", error);
        } catch (IOException error) {
            throw new ConversionException(INVALID_PDF, "Cannot read PDF", error);
        }
    }

    /** Проверяет разрешения документа и допустимое число страниц. */
    public static void validate(PDDocument document, ConversionOptions options) throws ConversionException {
        if (!document.getCurrentAccessPermission().canExtractContent()) {
            throw new ConversionException(EXTRACTION_FORBIDDEN, "PDF does not permit content extraction");
        }
        int pages = document.getNumberOfPages();
        if (pages < 1) throw new ConversionException(INVALID_PDF, "PDF has no pages");
        if (options.maxPages() > 0 && pages > options.maxPages())
            throw new ConversionException(LIMIT_EXCEEDED, "PDF exceeds page limit (" + options.maxPages() + ")");
    }
}
