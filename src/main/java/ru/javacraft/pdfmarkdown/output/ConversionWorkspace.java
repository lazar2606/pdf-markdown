package ru.javacraft.pdfmarkdown.output;

import ru.javacraft.pdfmarkdown.ConversionResult;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Владеет временными результатами до публикации новой папки назначения. */
public final class ConversionWorkspace implements AutoCloseable {
    private final Path destination;
    private final Path staging;
    private boolean published;

    /** Запоминает пути временной и конечной папок одной конвертации. */
    private ConversionWorkspace(Path destination, Path staging) {
        this.destination = destination;
        this.staging = staging;
    }

    /** Создаёт временную соседнюю папку, не разрешая заменять существующий результат. */
    public static ConversionWorkspace create(Path output) throws IOException {
        Path destination = output.toAbsolutePath().normalize();
        if (Files.exists(destination)) throw new FileAlreadyExistsException(destination.toString());
        Files.createDirectories(destination.getParent());
        Path staging = Files.createTempDirectory(destination.getParent(), ".pdf-markdown-");
        return new ConversionWorkspace(destination, staging);
    }

    /** Возвращает папку для записи ещё не опубликованных файлов. */
    public Path directory() { return staging; }

    /** Публикует готовую папку без перезаписи и возвращает окончательные пути. */
    public ConversionResult publish(ConversionResult result) throws IOException {
        Files.move(staging, destination);
        published = true;
        return new ConversionResult(destination, destination.resolve("document.md"), result.pages(),
                result.tables(), result.images(), result.warnings());
    }

    /** Удаляет временные файлы только при незавершённой конвертации. */
    @Override public void close() throws IOException {
        if (!published) OutputFiles.deleteTree(staging);
    }
}
