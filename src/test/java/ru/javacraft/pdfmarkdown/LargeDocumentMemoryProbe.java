package ru.javacraft.pdfmarkdown;

import com.fasterxml.jackson.databind.ObjectMapper;
import ru.javacraft.pdfmarkdown.cli.ConversionCli;
import java.nio.file.Path;

/** Запускает настоящий CLI с измерением heap в изолированной JVM нагрузочного теста. */
public final class LargeDocumentMemoryProbe {
    /** Запрещает создание экземпляров точки входа. */
    private LargeDocumentMemoryProbe() { }

    /** Использует обычные настройки CLI и сохраняет метрики даже при контролируемой ошибке. */
    public static void main(String[] args) throws Exception {
        int exit;
        try (var monitor = new HeapMonitor()) {
            exit = ConversionCli.run(new String[]{"convert", args[0], args[1]}, System.out, System.err);
            new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(Path.of(args[2]).toFile(), monitor.metrics());
        }
        System.exit(exit);
    }
}
