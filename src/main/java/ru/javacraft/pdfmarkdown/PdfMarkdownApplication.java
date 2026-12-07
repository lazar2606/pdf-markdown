package ru.javacraft.pdfmarkdown;

import ru.javacraft.pdfmarkdown.cli.ConversionCli;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

public final class PdfMarkdownApplication {
    /** Запрещает создание экземпляров точки входа CLI. */
    private PdfMarkdownApplication() { }

    /** Запускает CLI с UTF-8 в обоих потоках и возвращает код завершения операционной системе. */
    public static void main(String[] args) {
        PrintStream output = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        PrintStream errors = new PrintStream(System.err, true, StandardCharsets.UTF_8);
        System.exit(ConversionCli.run(args, output, errors));
    }
}
