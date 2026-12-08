package ru.javacraft.pdfmarkdown.cli;

import ru.javacraft.pdfmarkdown.ConversionOptions;
import ru.javacraft.pdfmarkdown.ConversionResult;
import ru.javacraft.pdfmarkdown.PdfMarkdownConverter;
import java.io.PrintStream;

public final class ConversionCli {
    /** Запрещает создание экземпляров обработчика командной строки. */
    private ConversionCli() { }

    /** Проверяет аргументы, выводит справку или возвращает код завершения конвертации. */
    public static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length == 0 || args.length == 1 && args[0].equals("--help")) {
            printHelp(out);
            return 0;
        }
        try {
            return convert(CliArguments.parse(args), out, err);
        } catch (IllegalArgumentException error) {
            err.println("Invalid arguments: " + error.getMessage());
            return 2;
        }
    }

    /** Выполняет конвертацию, не раскрывая пароль в аргументах процесса. */
    private static int convert(CliArguments args, PrintStream out, PrintStream err) {
        try {
            ConversionResult result = new PdfMarkdownConverter().convert(args.input(), args.output(), args.options());
            printResult(result, out, err);
            return 0;
        } catch (Exception error) {
            err.println("Conversion failed: " + error);
            return 1;
        }
    }

    /** Выводит назначение CLI и способ передачи пароля зашифрованного PDF. */
    private static void printHelp(PrintStream out) {
        out.println("Usage: java -jar pdf-markdown-*-exec.jar convert <input.pdf> <new-output-directory> [--ocr=true|false]");
        out.println("OCR is on by default. Use --ocr=false or --no-ocr to disable it; --ocr explicitly enables it.");
        out.println("OCR automatically selects scan DPI, noise filtering and layout for each page. No document type required.");
        out.println("Pages are unlimited by default. Optional --max-pages=N sets a limit; --max-pages=0 removes it.");
        out.println("Bundled rus+eng models need no installation. Optional recognition timeout: --ocr-timeout=120");
        out.println("Load additional .traineddata models with --ocr-tessdata=<directory> --ocr-language=<code[+code]>.");
        out.println("Legacy manual overrides (disable automatic selection): --ocr-language, --ocr-dpi, --ocr-psm, --ocr-denoise, --ocr-book");
        out.println("Optional encrypted PDF password: PDF_MARKDOWN_PASSWORD environment variable.");
        out.println("Without arguments or with --help, prints this help.");
    }

    /** Выводит пути и статистику в stdout, а предупреждения страниц в stderr. */
    private static void printResult(ConversionResult result, PrintStream out, PrintStream err) {
        out.printf("Markdown: %s%nPages: %d; tables: %d; images: %d; warnings: %d%n",
                result.markdown(), result.pages(), result.tables(), result.images(), result.warnings().size());
        for (ConversionResult.Warning warning : result.warnings()) {
            err.printf("Page %d [%s]: %s%n", warning.page(), warning.code(), warning.message());
        }
    }
}
