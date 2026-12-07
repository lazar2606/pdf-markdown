package ru.javacraft.pdfmarkdown.output;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

public final class OutputFiles {
    /** Запрещает создание экземпляров файловых утилит. */
    private OutputFiles() { }

    /** Удаляет принадлежащую конвертации временную папку вместе с содержимым. */
    public static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) return;
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }
}
