package ru.javacraft.pdfmarkdown.output;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import ru.javacraft.pdfmarkdown.ConversionException;
import ru.javacraft.pdfmarkdown.ConversionOptions;
import ru.javacraft.pdfmarkdown.model.Layout.Box;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import static ru.javacraft.pdfmarkdown.ConversionException.Reason.LIMIT_EXCEEDED;

/** Экспортирует видимые пиксели иллюстраций и контролирует объём результата. */
public final class RenderedAssets {
    private final Path root;
    private final PDDocument document;
    private final ConversionOptions options;
    private BufferedImage rendered;
    private int currentPage;
    private int count;
    private long bytes;

    /** Настраивает постраничный рендер и создаёт папку изображений. */
    public RenderedAssets(Path root, PDDocument document, ConversionOptions options) throws IOException {
        this.root = root;
        this.document = document;
        this.options = options;
        Files.createDirectories(root.resolve("assets"));
    }

    /** Возвращает число записанных PNG-файлов. */
    public int count() { return count; }

    /** Сохраняет полный снимок страницы, переиспользуя уже созданный файл. */
    public String page(int page) throws IOException {
        String name = "assets/page-%04d.png".formatted(page);
        if (!Files.exists(root.resolve(name))) save(render(page), name);
        return name;
    }

    /** Экспортирует компактный контрольный снимок книги, сохраняя обычный PNG-экспорт без изменений. */
    public String bookPreview(int page) throws IOException {
        String name = "assets/page-%04d.jpg".formatted(page);
        Path file = root.resolve(name);
        if (!Files.exists(file)) {
            if (count >= options.maxAssets()) throw new ConversionException(LIMIT_EXCEEDED, "Too many image assets");
            BookPreviewWriter.write(render(page), file);
            record(file);
        }
        return name;
    }

    /** Экспортирует видимую часть иллюстрации либо пропускает область вне CropBox. */
    public String image(int page, Box box) throws IOException {
        BufferedImage full = render(page);
        float scale = options.renderDpi() / 72;
        int x = Math.max(0, (int) Math.floor(box.left() * scale));
        int y = Math.max(0, (int) Math.floor(box.top() * scale));
        int right = Math.min(full.getWidth(), (int) Math.ceil(box.right() * scale));
        int bottom = Math.min(full.getHeight(), (int) Math.ceil(box.bottom() * scale));
        if (right <= x || bottom <= y) return null;
        String name = "assets/page-%04d-image-%04d.png".formatted(page, count + 1);
        save(full.getSubimage(x, y, right - x, bottom - y), name);
        return name;
    }

    /** Рендерит страницу после проверки лимита выделяемого пиксельного буфера. */
    private BufferedImage render(int pageNumber) throws IOException {
        if (rendered != null && currentPage == pageNumber) return rendered;
        checkPixels(document.getPage(pageNumber - 1), pageNumber);
        currentPage = pageNumber;
        PDFRenderer renderer = new PDFRenderer(document);
        renderer.setSubsamplingAllowed(true);
        rendered = renderer.renderImageWithDPI(pageNumber - 1, options.renderDpi(), ImageType.RGB);
        return rendered;
    }

    /** Отклоняет недопустимые размеры страницы до запуска рендерера. */
    private void checkPixels(PDPage page, int pageNumber) throws ConversionException {
        double scale = options.renderDpi() / 72d;
        double pixels = Math.ceil(page.getCropBox().getWidth() * scale) * Math.ceil(page.getCropBox().getHeight() * scale);
        if (!Double.isFinite(pixels) || pixels < 1 || pixels > options.maxRenderedPixels()) {
            throw new ConversionException(LIMIT_EXCEEDED, "Page " + pageNumber + " exceeds rendering pixel limit");
        }
    }

    /** Записывает PNG и обновляет ограничения числа файлов и общего размера. */
    private void save(BufferedImage image, String name) throws IOException {
        if (count >= options.maxAssets()) throw new ConversionException(LIMIT_EXCEEDED, "Too many image assets");
        Path file = root.resolve(name);
        if (!ImageIO.write(image, "png", file.toFile())) throw new IOException("PNG encoder unavailable");
        record(file);
    }

    /** Учитывает фактический объём любого экспортированного формата изображения. */
    private void record(Path file) throws IOException {
        count++;
        bytes += Files.size(file);
        checkOutputSize(0);
    }

    /** Проверяет суммарный объём PNG, Markdown и отчёта. */
    public void checkOutputSize(long textBytes) throws ConversionException {
        if (bytes + textBytes > options.maxOutputBytes()) {
            throw new ConversionException(LIMIT_EXCEEDED, "Output exceeds size limit");
        }
    }

    /** Освобождает пиксельный буфер после завершения обработки страницы. */
    public void releasePage() {
        if (rendered != null) rendered.flush();
        rendered = null;
    }
}
