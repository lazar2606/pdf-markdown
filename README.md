# PDF → Markdown

**English** · [Русский](README.ru.md)

PDF Markdown converts PDFs to Markdown with tables and illustrations. It provides
a Java API and a CLI. Conversion and OCR run locally, and the output can be opened
in Obsidian.

## Output

```text
my-document/
├── document.md
├── conversion-report.json
└── assets/
    ├── page-0001-image-0001.png
    └── ...
```

The Markdown includes headings, paragraphs, lists, bold and italic text, monospaced
blocks, HTTP(S) and mailto links, and GitHub Flavored Markdown (GFM) tables.
Illustrations use relative links such as `![](assets/...)`. Move the entire output
directory together to keep those links working.

Open `document.md` in Obsidian's reading view. HTML anchors of the form `page-N` and
comments preserve references to the original pages without visible page breaks.
Internal PDF links to pages, including links in the table of contents, point to
these anchors. Supported external links also work inside table cells.

Extraction considers block positions, font size and style, bookmarks, line spacing,
table separators, and columns. With at least three pages, headers and footers in the
outermost 7.5% of the page are removed if they recur on 60% of pages. Line breaks
within paragraphs are joined. Printed hyphens are preserved, and soft hyphens are
removed when lines are joined.

Images are exported as visible regions of the rendered page at 144 DPI in PNG,
accounting for rotation, CropBox, masks, clipping, and nested Form XObjects.
Overlapping images are merged. The export preserves the appearance of the illustration
at the render resolution. Pages with vector graphics include a separate preview
linked after the page text.

## Build and CLI

Build with JDK 17 or later and Maven. Run these commands from the repository root
to build the CLI and convert the included sample with both text and a scanned page.

```powershell
mvn package
java -jar target/pdf-markdown-0.0.1-SNAPSHOT-exec.jar convert "src/test/resources/pdf/mixed-business-document-with-scan.pdf" "target/sample-conversion"
```

Choose a destination directory that does not exist. The converter preserves existing
files and removes its temporary output if conversion fails. Use the regular JAR as a
dependency or the self-contained `-exec.jar` to run the CLI.

For encrypted PDFs, set `PDF_MARKDOWN_PASSWORD` in the environment. The CLI's exit
codes are `0` for success, `1` for a conversion error, and `2` for invalid arguments
or an unknown command. Run with `--help` or without arguments to see the usage
message. Page warnings are recorded in `conversion-report.json`.

The CLI writes stdout and stderr in UTF-8 regardless of the JVM's default encoding.
Markdown and JSON also use UTF-8. In older versions of Windows PowerShell, set the
session encoding before running the CLI.

```powershell
$OutputEncoding = [Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)
```

## OCR

OCR is enabled by default for pages without a text layer.

```powershell
java -jar target/pdf-markdown-0.0.1-SNAPSHOT-exec.jar convert "C:/docs/scan.pdf" "C:/vault/scan"
# Convert to a separate directory with OCR disabled
java -jar target/pdf-markdown-0.0.1-SNAPSHOT-exec.jar convert "C:/docs/scan.pdf" "C:/vault/scan-no-ocr" --ocr=false
```

`--ocr` is shorthand for `--ocr=true`. `--no-ocr` is shorthand for `--ocr=false`.
When the switch is repeated, its last value takes effect. Place all flags after the
input path and the output directory.

Tesseract 5.5.3 and Leptonica 1.87.0 ship as native libraries through JavaCPP
Presets 1.5.14. The Russian and English models are read from the JAR. The JVM
processes documents locally with the bundled engine and models.
[JavaCPP Presets](https://github.com/bytedeco/javacpp-presets/tree/1.5.14/tesseract) · [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast)

The Java API calls the native OCR engine through JNI. The dependencies provide
native binaries for these desktop platforms.

| OS | JVM architectures |
| --- | --- |
| Windows | x86_64 |
| Linux | x86_64, ARM64 |
| macOS | Intel x86_64, Apple Silicon ARM64 |

OCR has been tested on Windows x86_64 with Cyrillic paths and on Linux x86_64 in
the `eclipse-temurin:17-jre-jammy` container with networking disabled. macOS, ARM64,
and musl-based Linux distributions such as Alpine remain unverified. Windows ARM64
and 32-bit JVMs are outside the bundled platform set.

JavaCPP extracts the native libraries to its user cache. The cache directory must be
writable and allow native library loading. To select a different directory, pass
`-Dorg.bytedeco.javacpp.cachedir=/path/to/cache` before `-jar`. The native libraries are
loaded only when OCR is used.

### Automatic page analysis

The default settings analyze each page separately and work with books, invoices,
memos, and mixed documents without a document type flag.

- Pages with a text layer use direct extraction.
- DPI is estimated from the size and placement of the largest raster image covering
  at least a quarter of the page. It is rounded to a multiple of 25 within 150–300 DPI,
  with 300 DPI as the fallback.
- On a light background, a 5×5 window detects isolated dark dots. Pages with
  substantial speckle noise use a 3×3 median filter and sparse text mode (PSM 11).
  Clean pages use automatic layout analysis (PSM 3) without filtering.
- The default language combination is `rus+eng`. On noisy pages with at least 30 Latin
  letters and fewer than one Cyrillic letter per ten Latin letters, Tesseract tries
  `eng` alone to reduce substitutions between similar letters.
- Layout analysis preserves paragraphs, detects large headings, crops photographs,
  and reconstructs reading order. A table of contents with a standalone Russian
  heading (`Оглавление` or `Содержание`) gets an additional PSM 6 pass to preserve
  page numbers on the right. Its entries stay as text.
- On structured OCR pages, stable alignment across at least three columns outside
  illustrations can produce a table. Two-column indexes and title–page-number
  pairs stay as text. Digital pages use the rules for ruled and borderless tables.
- Scanned pages are also checked for closed table grids. Grid lines are removed, and
  the region is recognized separately at 0°, 90°, 180°, and 270° with PSM 6.
  Selection uses the amount and confidence of recognized letters and digits. Grid
  boundaries define the cells, including empty cells and totals. A confirmed region
  is masked only in the temporary image used for page OCR. The surrounding text and
  source preview retain their original orientation.

Grid detection looks for rectangular grids on light backgrounds with at least two
rows and two columns. It considers up to 16 grids per page and 1,024 cells per grid.
Densely shaded areas are rejected before OCR. A candidate needs at least four
recognized words, word-length-weighted confidence of at least 60 out of 100, and a
combined letter-and-digit score of at least 200. Unconfirmed grids remain available
to page OCR. Check the original scan for skewed grids, complex merged cells, partial
lines, and dark tables.

`conversion-report.json` lists the effective settings for each page in `ocrPages`.
The top-level `ocr` field records the requested settings, with `automatic: true`
by default. Each confirmed raster table in `ocrPages[].tables` includes its region
in PDF points, clockwise rotation in `clockwiseRotationDegrees`, row and column
counts, confidence, and the settings used for that pass.

Illustrations use PNG. Structured OCR pages link to a JPEG preview at 90% quality
and `renderDpi` (144 by default). A page with no usable text is exported as a full-page
PNG. The converter reads the original PDF without changing it.

### Additional OCR settings

Use `--ocr=false` or `--no-ocr` to disable OCR. `--ocr-timeout` sets a timeout of
1–600 seconds for each recognition pass and defaults to 120 seconds. You can set it
while keeping automatic analysis enabled.

Any of the flags in this table selects manual mode. For settings you omit, the CLI
uses the defaults shown below.

| Flag | Default in manual mode | Purpose |
| --- | --- | --- |
| `--ocr-language=rus+eng` | `rus+eng` | One language code or several joined with `+` |
| `--ocr-dpi=300` | `300` | Recognition resolution from 72 to 300 DPI |
| `--ocr-psm=3` | `3` | 3 for layout analysis, 4 for a column, 6 for a block, 11 for sparse text |
| `--ocr-denoise=true\|false` | `false` | 3×3 median filter |
| `--ocr-book=true\|false` | `false` | Structured formatting, requires PSM 3 |

Use `--ocr-tessdata` to point to a directory containing external Tesseract LSTM
models named `<code>.traineddata`. This example uses a local `deu.traineddata`
model and the bundled English model.

```powershell
java -jar target/pdf-markdown-0.0.1-SNAPSHOT-exec.jar convert scan.pdf result '--ocr-tessdata=C:\files\tessdata' --ocr-language=deu+eng
```

For each selected language, a file in the specified directory takes precedence.
If the directory has no matching file, `rus` and `eng` fall back to their bundled
models. Other languages require their own files. Conversion fails if a requested
model is missing or cannot be loaded. Passing only `--ocr-tessdata` keeps automatic
analysis enabled.

In Java, select external models with
`OcrOptions.defaults().withTessdata(Path.of("C:/files/tessdata"), "deu+eng")`
and pass the result to `ConversionOptions.withOcr(...)`.
`ConversionOptions.defaults()` enables automatic OCR. Use
`.withOcr(OcrOptions.defaults().withEnabled(false))` to disable it.
Existing constructors with explicitly specified OCR settings select manual mode.

OCR and layout recovery can make mistakes on complex tables, columns, photographs
with text, and unusual fonts. The OCR path preserves text content and joins
hyphenated lines heuristically. On structured pages, paragraphs scoring below 35 out
of 100 on average are discarded. Numeric columns are preserved even when recognized
as separate paragraphs. Tables without a recognized grid can be reconstructed from
word alignment, including on slightly tilted scans. These tables get the
`TABLE_LAYOUT_REVIEW` warning and a link to the original scan for comparison.

OCR runs on pages without a nonempty text layer. Images embedded in digital pages
are exported as illustrations. A recognized page or table gets `OCR_APPLIED` in the
report. Pages with no OCR text are saved as previews with `OCR_EMPTY` and
`NO_TEXT_LAYER`. In sparse text mode (PSM 11), words scoring below 35 are discarded.
If fewer than half of the words score at least 50 out of 100, the output keeps the
source preview and any confirmed raster tables, and the report records
`OCR_LOW_CONFIDENCE`.

Engine errors, OCR timeouts, and resource limits cause exit code `1` and prevent
publication of partial output. The engine checks its deadline cooperatively.
Language retries, the extra table-of-contents pass, and each table orientation have
their own deadlines. Temporary OCR images are deleted after processing.

## Use as a Java library

Install the library from source into your local Maven repository.

```powershell
mvn install
```

Add the dependency to your project. Maven resolves JavaCPP and its native binaries
transitively.

```xml
<dependency>
    <groupId>ru.javacraft</groupId>
    <artifactId>pdf-markdown</artifactId>
    <version>0.0.1-SNAPSHOT</version>
</dependency>
```

```java
import java.nio.file.Path;
import ru.javacraft.pdfmarkdown.ConversionOptions;
import ru.javacraft.pdfmarkdown.ConversionResult;
import ru.javacraft.pdfmarkdown.PdfMarkdownConverter;

ConversionOptions options = ConversionOptions.defaults();
ConversionResult result = new PdfMarkdownConverter().convert(
        Path.of("source.pdf"), Path.of("new-output-directory"), options);
```

The API requires Java 17 or later and can throw `IOException`. The regular JAR
includes the language models. If you assemble the classpath manually, add the
transitive dependencies as well. The executable JAR includes all CLI dependencies
and native binaries.

### Change the base package

Run the script from Git Bash to use your own base package.

```bash
bash scripts/change-package.sh com.example
mvn clean verify
```

The script reads the current base package from `pom.xml`. The example sets the
Maven `groupId` to `com.example` and moves the Java sources and tests to
`com.example.pdfmarkdown`. It also updates imports, the CLI entry point, and
examples in both READMEs. The Maven artifact ID stays `pdf-markdown`.

## Code structure

The internal packages live under `ru.javacraft.pdfmarkdown`.

- `conversion` loads the PDF and processes the document page by page.
- `extraction` extracts characters, lines, links, tables, and graphics.
- `model` defines the geometry of blocks and pages.
- `render` analyzes structure and renders Markdown.
- `output` writes images and the report and publishes the completed directory.
- `cli` parses arguments and reports conversion results.
- `ocr` handles Tesseract, model loading, TSV output, deadlines, and temporary images.

[Conversion sequence](docs/flows/pdf-markdown.puml) · [CLI data flow](docs/data-flows/pdf-markdown.puml)

Methods and constructors in production and test code are limited to 20 lines,
including blank lines and annotations. Each explicit method and constructor has
Javadoc. `var` is reserved for tests. `SourceStyleTest` checks these rules against the
Java AST during `mvn test` using the JDK.

## Limits

The defaults allow a 100 MiB input PDF, 2,000 image files, 25 million pixels per
page render, and 250 MiB of total output. The page count is unlimited by default
(`maxPages = 0`). Oversized pages are rejected before allocating a render buffer.
PDFBox uses temporary disk space for the document cache, and text and images are
processed page by page.

A positive page limit is inclusive and checked before conversion, so exceeding it
produces no partial output. Setting the limit to zero keeps all other limits in force.

```powershell
# Use the default unlimited page count
java -jar "target/pdf-markdown-0.0.1-SNAPSHOT-exec.jar" convert "input.pdf" "unlimited-output"
# Accept documents with up to 500 pages
java -jar "target/pdf-markdown-0.0.1-SNAPSHOT-exec.jar" convert "input.pdf" "bounded-output" --max-pages=500
# Explicitly disable the page limit
java -jar "target/pdf-markdown-0.0.1-SNAPSHOT-exec.jar" convert "input.pdf" "another-output" --max-pages=0
```

In Java, use `ConversionOptions.defaults().withMaxPages(500)` to set a limit and
`.withMaxPages(0)` to disable it. Negative values are invalid. `PageLimitTest`
converts 1,000 pages through the CLI with default settings and verifies that a limit
of 500 accepts 500 pages and rejects 501.

Decoded images and Form XObjects are cached only for the current page and released
after each pass, including on failure. The font cache is shared across pages.
Use process isolation and timeouts when processing untrusted PDFs.

Set a Java heap limit with `-Xmx` before `-jar`.

```powershell
java -Xmx512m -jar "target/pdf-markdown-0.0.1-SNAPSHOT-exec.jar" convert "input.pdf" "new-output-directory"
```

Tesseract, Leptonica, JVM thread stacks, and other native resources can use
additional memory outside the Java heap. Peak usage depends on the size and
complexity of individual pages.

### Memory stress test

```powershell
mvn test "-Dtest=LargeDocumentMemoryTest" "-Dpdf.memory.integration.enabled=true"
# Repeat with a different heap limit for the child process
mvn test "-Dtest=LargeDocumentMemoryTest" "-Dpdf.memory.integration.enabled=true" "-Dpdf.memory.heap.mb=512"
```

This opt-in test generates two 500-page PDFs, one with a text layer and one
containing only scans. Each page has its own 1240×1754 image, for more than a
billion source pixels in each document. The test runs the real CLI in a child JVM
with `-Xmx256m` by default and `-XX:+ExitOnOutOfMemoryError`. All 500 scanned pages
use the bundled OCR engine with automatic settings.

The test checks successful completion, all 500 page anchors, exported images, the
OCR report, and the absence of `OutOfMemoryError`. Each child process has a
30-minute deadline. Unique directories under `target/memory-diagnostics` contain
the input PDF, result, `cli.log`, `gc.log`, process ID, and `memory.json`. The JSON
records the heap limit, peak heap occupancy sampled every 50 ms, garbage collection
count, and conversion time. These measurements cover the child process's Java heap
and exclude native OCR memory. Maven and fixture generation run outside the child
process's heap limit and conversion timing.

## Accuracy and limitations

PDFs usually store drawing instructions. Heading levels, paragraphs, lists, and
column order are reconstructed heuristically, so accuracy varies with the source
layout.

- The converter uses Tabula's grid detection on visible borders and assigns each
  PDF character to one cell. Incomplete grids are preserved as text with a page
  preview. The borderless detector looks for stable columns and numerical evidence
  across at least three rows and skips numbered lists. GFM treats the first row as
  the header. Merged cells, nested tables, repeated headers, and multipage tables
  may require editing. Ambiguous layouts can trigger `TABLE_LAYOUT_REVIEW` and a
  link to the source preview.
- Scans without a text layer use OCR by default. When OCR is disabled or produces no
  usable text, the output includes a full-page PNG with `NO_TEXT_LAYER`. OCR
  accuracy depends on scan resolution, orientation, contrast, and active languages.
- Formulas, footnotes, free-form layouts, vertical text, right-to-left text, and
  complex diagrams may be incomplete in Markdown. Vector graphics can trigger a
  `PAGE_PREVIEW` link. Corrupt font encodings can leave some characters unreadable.
- The output focuses on text, tables, and visible illustrations. Exact colors,
  fonts, and element sizes, HTML row and column spans, interactive forms,
  and attachments are outside that scope. Code is exported
  in blocks without language detection. Tiled images can produce several files.

The conversion report includes counts of pages, tables, and images, plus warnings
with the relevant page numbers. Use the page previews to verify details where
accuracy matters.

## Tests

```powershell
mvn test
# Test sample-table.pdf, sample-heavy.pdf, and sample10.pdf in the given directory
mvn test "-Dpdf.samples=C:/docs"
# Disable the mixed-content PDF test
mvn test "-Dpdf.mixed.enabled=false"
# Run the mixed-content PDF test on its own
mvn test "-Dtest=MixedContentPdfTest"
# Skip tests that respect the shared native OCR switch
mvn test "-Dpdf.ocr.integration.enabled=false"
# Test the supplied noisy scan containing an invoice and a memo
mvn test "-Dpdf.ocr.sample=C:/docs/sample-scanned.pdf"
# Test selected pages from the supplied scanned book
mvn test "-Dpdf.ocr.book=C:/docs/book.pdf"
# Test a sideways form scan with a multilevel table header
mvn test "-Dpdf.ocr.employment=C:/docs/employment-form.pdf"
```

`MixedContentPdfTest` runs by default. It converts a local fixture built from a
public business document with a ninth, scanned page added. The test verifies both
conversion modes, with and without OCR. It checks text, headings, Unicode, table
rows, block order, PNG illustrations, page previews, and warnings. The OCR pass
recognizes Russian and English with the bundled engine and runs offline.
[Local fixture](src/test/resources/pdf/mixed-business-document-with-scan.pdf) · [Public source](https://freetoolsforweb.com/sample-files/documents/pdf) · [Fixture notes and SHA-256](src/test/resources/pdf/README.md)

Other tests generate PDFs with Cyrillic text, tables, lists, columns, links, raster
and vector graphics, page rotation, CropBox settings, and nested forms. They also
check CLI commands, exit codes, passwords, PDF permissions, limits, and cleanup
after failure.

`TesseractIntegrationTest` runs by default. It checks Russian and English OCR in all
four supported segmentation modes with denoising, tests paths with Cyrillic letters
and spaces, and verifies external models, including missing and corrupt files.
`NativeImageTest` checks that denoising removes speckle noise and preserves strokes.

`RotatedRussianTableOcrTest` checks a stored Russian scan with a regular table and the
same table rotated 90° and 270° within the page. The default checks cover all cells
and Markdown rows, including an empty total-row cell and decimal commas. The test
verifies the reported correction and writes diagnostics to
`target/ocr-diagnostics/rotated-russian-table`. Disable this test with
`-Dpdf.ocr.rotated.enabled=false`.

`UpsideDownTableOcrTest` checks a 180° table without surrounding text and runs
regardless of `pdf.ocr.integration.enabled` and `pdf.ocr.rotated.enabled`.
`RasterGridDetectorTest` checks that grids suggested by shading or photographs are
rejected. `RasterTablesTest` checks that unconfirmed regions remain visible to
page OCR.

`ScannedPageOrientationTest` checks entire scanned pages rotated by 90° or 270° with
zero rotation in the PDF metadata. The converter chooses a readable orientation
before extracting text and tables, records the correction in
`ocrPages[].pageRotationDegrees`, and uses that orientation in the source preview.
The PDF on disk remains intact.

Raster grid detection tolerates slightly tilted lines and merged headers. Text in
wide tables is refined cell by cell to keep neighboring columns separate. Group
headings are excluded from individual column headings. Lines with large gaps between
form labels and values retain their line breaks.

`EmploymentScanIntegrationTest` uses the path supplied in `pdf.ocr.employment` to
check a two-page scanned form with ten columns, dates, and an expected block order.
The personal PDF stays outside the repository. `-Dpdf.ocr.integration.enabled=false`
disables tests that respect that setting, including `OcrMonitorTest` and the OCR
variant of `MixedContentPdfTest`. The non-OCR variant and bundled model checksum
checks run independently.

`NoisyScanIntegrationTest` uses the path in `pdf.ocr.sample` for a specific
`sample-scanned.pdf` containing an invoice and a memo. It checks headings, the invoice
number, the `$4.50` price, totals, and key lines. For this scan, automatic analysis
selects `eng`, PSM 11, denoising, and 200 DPI. Rendering at a higher DPI interpolates
the original pixels and can change OCR results. The PDF stays outside the repository
and the shared native OCR switch applies.

`BookScanIntegrationTest` uses the path in `pdf.ocr.book` to check six representative
pages from a scanned book. It covers the contents, a chapter opening, and four
pages with photographs using automatic OCR. It checks headings, contents page
numbers, English names, links to cropped illustrations, and the absence of spurious
tables. The complete book stays outside the repository. The default tests cover book
mode on a generated bilingual scan and test layout, hyphenation, and filtering
independently of the native engine.

The build pins Apache PDFBox to 2.0.37 and uses Tabula Java 1.0.5. Tabula's
transitive Bouncy Castle dependencies are excluded.
[Apache PDFBox](https://pdfbox.apache.org/download.html) · [Tabula Java 1.0.5](https://github.com/tabulapdf/tabula-java/releases/tag/v1.0.5)
