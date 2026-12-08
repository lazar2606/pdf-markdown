package ru.javacraft.pdfmarkdown.cli;

import ru.javacraft.pdfmarkdown.ConversionOptions;
import ru.javacraft.pdfmarkdown.ocr.OcrOptions;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

record CliArguments(Path input, Path output, ConversionOptions options) {
    private static final Set<String> FLAGS = Set.of("--ocr", "--ocr-language", "--ocr-timeout", "--ocr-dpi",
            "--ocr-psm", "--ocr-denoise", "--ocr-book", "--ocr-tessdata", "--max-pages");

    /** Проверяет команду и разбирает необязательные ограничения и OCR-флаги после путей файлов. */
    static CliArguments parse(String[] args) {
        if (args.length < 3 || !args[0].equals("convert")) {
            throw new IllegalArgumentException("Expected: convert <input.pdf> <new-output-directory> [--ocr=true|false]");
        }
        Map<String, String> flags = flags(args);
        ConversionOptions options = ConversionOptions.defaults().withPassword(System.getenv("PDF_MARKDOWN_PASSWORD"));
        options = options.withMaxPages(Integer.parseInt(flags.getOrDefault("--max-pages", Integer.toString(options.maxPages()))));
        return new CliArguments(Path.of(args[1]), Path.of(args[2]), options.withOcr(ocrOptions(flags)));
    }

    /** Собирает только поддерживаемые флаги, сохраняя последнее явно заданное значение. */
    private static Map<String, String> flags(String[] args) {
        Map<String, String> values = new HashMap<>();
        for (int index = 3; index < args.length; index++) {
            String argument = args[index];
            if (argument.equals("--ocr")) argument = "--ocr=true";
            if (argument.equals("--no-ocr")) argument = "--ocr=false";
            int separator = argument.indexOf('=');
            String key = separator < 0 ? argument : argument.substring(0, separator);
            if (separator < 0 || !FLAGS.contains(key)) throw new IllegalArgumentException("Unknown flag: " + argument);
            values.put(key, argument.substring(separator + 1));
        }
        return values;
    }

    /** Создаёт типизированные настройки OCR, проверяя диапазоны через конструктор. */
    private static OcrOptions ocrOptions(Map<String, String> flags) {
        OcrOptions defaults = OcrOptions.defaults();
        return new OcrOptions(flags.containsKey("--ocr") ? enabled(flags, "--ocr") : defaults.enabled(),
                flags.getOrDefault("--ocr-language", defaults.languages()),
                Integer.parseInt(flags.getOrDefault("--ocr-timeout", Integer.toString(defaults.timeoutSeconds()))),
                Integer.parseInt(flags.getOrDefault("--ocr-dpi", Integer.toString(defaults.dpi()))),
                Integer.parseInt(flags.getOrDefault("--ocr-psm", Integer.toString(defaults.pageSegMode()))),
                enabled(flags, "--ocr-denoise"), enabled(flags, "--ocr-book"), automatic(flags), tessdata(flags));
    }

    /** Принимает явную папку моделей, не читая её при разборе аргументов. */
    private static Path tessdata(Map<String, String> flags) {
        String directory = flags.get("--ocr-tessdata");
        if (directory == null) return null;
        if (directory.isBlank()) throw new IllegalArgumentException("--ocr-tessdata must be a directory path");
        return Path.of(directory);
    }

    /** Оставляет автоматический анализ по умолчанию; явные настройки качества включают прежнее ручное поведение. */
    private static boolean automatic(Map<String, String> flags) {
        return flags.keySet().stream().noneMatch(key -> Set.of("--ocr-language", "--ocr-dpi", "--ocr-psm",
                "--ocr-denoise", "--ocr-book").contains(key));
    }

    /** Отбрасывает опечатки в переключателе вместо неявного отключения OCR. */
    private static boolean enabled(Map<String, String> flags, String flag) {
        String value = flags.getOrDefault(flag, "false");
        if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) {
            throw new IllegalArgumentException(flag + " must be true or false");
        }
        return Boolean.parseBoolean(value);
    }
}
