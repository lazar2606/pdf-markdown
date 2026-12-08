package ru.javacraft.pdfmarkdown.ocr;

import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.tesseract.ByteVector;
import org.bytedeco.tesseract.FileReader;
import ru.javacraft.pdfmarkdown.ConversionException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static ru.javacraft.pdfmarkdown.ConversionException.Reason.OCR_FAILED;

/** Передаёт модели нативному API через Java, включая Windows с Unicode-путями. */
final class OcrModelReader extends FileReader {
    private static final Pattern MODEL = Pattern.compile("([a-z][a-z0-9_]*)\\.traineddata");
    private final Path directory;
    private IOException failure;

    /** Создаёт callback, который живёт до освобождения экземпляра TessBaseAPI. */
    OcrModelReader(Path directory) { this.directory = directory; }

    /** Проверяет явно настроенную папку перед первым обращением к нативному движку. */
    void validateDirectory() throws IOException {
        if (directory != null && !Files.isDirectory(directory)) {
            throw new ConversionException(OCR_FAILED, "OCR tessdata directory is unavailable: " + directory);
        }
    }

    /** Читает модели по проверенному имени, сохраняя ошибку до выхода из JNI. */
    @Override public boolean call(BytePointer filename, ByteVector data) {
        String path = filename.getString(StandardCharsets.UTF_8).replace('\\', '/');
        String name = path.substring(path.lastIndexOf('/') + 1);
        Matcher model = MODEL.matcher(name);
        if (!model.matches()) return false;
        String language = model.group(1);
        if (directory == null && !BundledModels.includes(language)) return false;
        try {
            data.put(read(language, name));
            return true;
        } catch (IOException error) {
            if (failure == null) failure = error;
            return false;
        }
    }

    /** Использует файл из заданной папки, затем ищет отсутствующую модель во встроенном наборе. */
    private byte[] read(String language, String name) throws IOException {
        if (directory == null) return BundledModels.read(language);
        Path file = directory.resolve(name);
        try {
            if (!Files.readAttributes(file, BasicFileAttributes.class).isRegularFile()) {
                throw new ConversionException(OCR_FAILED, "OCR model is not a regular file: " + file);
            }
            return Files.readAllBytes(file);
        } catch (NoSuchFileException error) {
            if (BundledModels.includes(language)) return BundledModels.read(language);
            throw new ConversionException(OCR_FAILED, "OCR model is missing: " + file, error);
        } catch (IOException error) {
            throw new ConversionException(OCR_FAILED, "Cannot read OCR model: " + file, error);
        }
    }

    /** Восстанавливает исходную ошибку чтения после возврата из нативного API. */
    void verify() throws IOException {
        if (failure != null) throw failure;
    }
}
