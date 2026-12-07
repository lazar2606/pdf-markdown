package ru.javacraft.pdfmarkdown.ocr;

import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.tesseract.ByteVector;
import org.bytedeco.tesseract.FileReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Передаёт модели из JAR нативному API без fopen, включая Windows с Unicode-путями. */
final class BundledModelReader extends FileReader {
    private IOException failure;

    /** Создаёт callback, который живёт до освобождения экземпляра TessBaseAPI. */
    BundledModelReader() { }

    /** Копирует только известные модели; исключения не пересекают границу JNI. */
    @Override public boolean call(BytePointer filename, ByteVector data) {
        String path = filename.getString(StandardCharsets.UTF_8).replace('\\', '/');
        String name = path.substring(path.lastIndexOf('/') + 1);
        if (!name.equals("eng.traineddata") && !name.equals("rus.traineddata")) return false;
        try {
            data.put(BundledModels.read(name.substring(0, 3)));
            return true;
        } catch (IOException error) {
            failure = error;
            return false;
        }
    }

    /** Восстанавливает исходную ошибку чтения ресурса после возврата из нативного API. */
    void verify() throws IOException {
        if (failure != null) throw failure;
    }
}
