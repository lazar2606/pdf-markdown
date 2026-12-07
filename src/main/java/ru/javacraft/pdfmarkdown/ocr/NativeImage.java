package ru.javacraft.pdfmarkdown.ocr;

import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.leptonica.PIX;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.bytedeco.leptonica.global.leptonica.pixDestroy;
import static org.bytedeco.leptonica.global.leptonica.pixReadMem;
import static org.bytedeco.leptonica.global.leptonica.pixMedianFilter;

/** Владеет памятью изображения Leptonica независимо от кодировки пути файла. */
final class NativeImage implements AutoCloseable {
    private final PIX value;

    /** Запоминает изображение, освобождаемое через pixDestroy. */
    private NativeImage(PIX value) { this.value = value; }

    /** Декодирует PNG из памяти, не передавая платформенные пути нативной библиотеке. */
    static NativeImage load(Path image, boolean denoise) throws IOException {
        byte[] bytes = Files.readAllBytes(image);
        try (BytePointer input = new BytePointer(bytes)) {
            PIX value = pixReadMem(input, bytes.length);
            if (value == null || value.isNull()) throw new IOException("Cannot decode OCR image");
            return new NativeImage(denoise ? denoise(value) : value);
        }
    }

    /** Удаляет одиночные точки медианой 3×3, освобождая исходный буфер также при ошибке фильтра. */
    private static PIX denoise(PIX original) throws IOException {
        try {
            PIX filtered = pixMedianFilter(original, 3, 3);
            if (filtered == null || filtered.isNull()) throw new IOException("Cannot denoise OCR image");
            return filtered;
        } finally {
            pixDestroy(original);
        }
    }

    /** Возвращает заимствованный указатель, действительный до закрытия изображения. */
    PIX value() { return value; }

    /** Освобождает память C-библиотеки тем же API, которым изображение было создано. */
    @Override public void close() { pixDestroy(value); }
}
