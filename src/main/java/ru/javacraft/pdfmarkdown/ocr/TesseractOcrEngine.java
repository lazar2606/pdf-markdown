package ru.javacraft.pdfmarkdown.ocr;

import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.Loader;
import org.bytedeco.tesseract.TessBaseAPI;
import ru.javacraft.pdfmarkdown.ConversionException;
import ru.javacraft.pdfmarkdown.model.Layout.Glyph;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrPage;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrBookParser;
import ru.javacraft.pdfmarkdown.ocr.layout.OcrRegions;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import static org.bytedeco.tesseract.global.tesseract.OEM_LSTM_ONLY;
import static org.bytedeco.tesseract.global.tesseract.TessDeleteText;
import static ru.javacraft.pdfmarkdown.ConversionException.Reason.OCR_FAILED;

/** Использует поставляемый JavaCPP Tesseract внутри JVM без отдельной программы или сети. */
public final class TesseractOcrEngine implements OcrEngine {
    /** Создаёт движок лениво: загрузка нативных библиотек происходит только при распознавании. */
    public TesseractOcrEngine() { }

    /** Распознаёт PNG встроенным движком с моделями из ресурсов этой библиотеки. */
    @Override public List<Glyph> recognize(Path image, OcrOptions options) throws IOException {
        return recognizePage(image, options).glyphs();
    }

    /** Сохраняет структуру и изображения, если выбран анализ разметки страницы. */
    @Override public OcrPage recognizePage(Path image, OcrOptions options) throws IOException {
        return recognizeImage(image, options, false);
    }

    /** Сохраняет все числовые слова таблицы и отключает исключение вертикальных колонтитулов. */
    @Override public OcrPage recognizeRegion(Path image, OcrOptions options) throws IOException {
        return recognizeImage(image, options, true);
    }

    /** Проверяет направление строк без распознавания букв и без отдельной модели OSD. */
    @Override public boolean isSideways(Path image, OcrOptions options) throws IOException {
        if (Thread.currentThread().isInterrupted()) throw new ConversionException(OCR_FAILED, "OCR was interrupted");
        try (BundledModelReader models = new BundledModelReader();
             TessBaseAPI api = new TessBaseAPI(); NativeImage raster = NativeImage.load(image, false)) {
            initialize(api, models, options);
            api.SetPageSegMode(3);
            api.SetImage(raster.value());
            api.SetSourceResolution(options.dpi());
            return TextDirection.sideways(api);
        } catch (LinkageError | RuntimeException error) {
            throw new ConversionException(OCR_FAILED, "Cannot analyze bundled OCR layout", error);
        }
    }

    /** Владеет ресурсами одного прохода изображения страницы или выделенной области. */
    private OcrPage recognizeImage(Path image, OcrOptions options, boolean region) throws IOException {
        if (Thread.currentThread().isInterrupted()) throw new ConversionException(OCR_FAILED, "OCR was interrupted");
        try (BundledModelReader models = new BundledModelReader();
             TessBaseAPI api = new TessBaseAPI(); NativeImage raster = NativeImage.load(image, options.denoise())) {
            initialize(api, models, options);
            api.SetPageSegMode(options.pageSegMode());
            api.SetImage(raster.value());
            api.SetSourceResolution(options.dpi());
            return recognize(api, options, region);
        } catch (LinkageError | RuntimeException error) {
            throw new ConversionException(OCR_FAILED, "Cannot load bundled OCR for " + Loader.getPlatform(), error);
        }
    }

    /** Загружает модели callback-ом из JAR, не используя TESSDATA_PREFIX или PATH. */
    private void initialize(TessBaseAPI api, BundledModelReader models, OcrOptions options) throws IOException {
        int status = api.Init("pdf-markdown-bundled-tessdata", 0, options.languages(), OEM_LSTM_ONLY,
                (BytePointer) null, 0, null, null, false, models);
        models.verify();
        if (status != 0) {
            throw new ConversionException(OCR_FAILED, "Cannot initialize bundled OCR models");
        }
    }

    /** Распознаёт страницу и повторно анализирует оглавление с отдельным лимитом времени. */
    OcrPage recognize(TessBaseAPI api, OcrOptions options, boolean region) throws IOException {
        recognizePass(api, options.timeoutSeconds());
        OcrPage result = readWords(api, options, region);
        if (!region && options.bookLayout() && result.isContents()) {
            api.SetPageSegMode(6);
            recognizePass(api, options.timeoutSeconds());
            return readWords(api, options, false).withContentsHeading(result);
        }
        return result;
    }

    /** Запускает один нативный проход с собственным сроком и сигналом прерывания. */
    private void recognizePass(TessBaseAPI api, int timeoutSeconds) throws IOException {
        try (OcrMonitor monitor = new OcrMonitor(timeoutSeconds * 1000)) {
            monitor.verify(api.Recognize(monitor.value()));
        }
    }

    /** Копирует UTF-8-результат до освобождения буфера API правильным нативным deleter. */
    private OcrPage readWords(TessBaseAPI api, OcrOptions options, boolean region) throws IOException {
        BytePointer text = api.GetTSVText(0);
        if (text == null || text.isNull()) throw new ConversionException(OCR_FAILED, "Embedded OCR returned no TSV data");
        try {
            String tsv = text.getString(StandardCharsets.UTF_8);
            tsv = TesseractTsvParser.HEADER + tsv;
            if (region) return OcrBookParser.parse(tsv, options.dpi(), new OcrRegions(List.of(), List.of()), true);
            if (options.bookLayout()) return OcrBookParser.parse(tsv, options.dpi(), OcrRegionReader.read(api, options.dpi()));
            if (options.pageSegMode() == 11) return TesseractTsvParser.parseSparsePage(tsv, options.dpi());
            return OcrPage.text(TesseractTsvParser.parse(tsv, options.dpi()));
        } finally {
            TessDeleteText(text);
        }
    }
}
