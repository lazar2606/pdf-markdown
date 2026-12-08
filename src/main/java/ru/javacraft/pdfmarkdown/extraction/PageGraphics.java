package ru.javacraft.pdfmarkdown.extraction;

import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.util.Matrix;
import org.apache.pdfbox.pdmodel.graphics.image.PDImage;
import technology.tabula.Ruling;

import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static ru.javacraft.pdfmarkdown.model.Layout.*;

/** Visits actual painted occurrences, including images in nested form XObjects. */
public final class PageGraphics extends PDFGraphicsStreamEngine {
    private final List<Box> images = new ArrayList<>();
    private final List<Box> paths = new ArrayList<>();
    private final GeneralPath path = new GeneralPath();
    private final List<Box> rectangles = new ArrayList<>();
    private final PageRulings rulings = new PageRulings();
    private boolean rectangleOnly;
    private double scanArea;
    private double scanResolution;

    /** Оценивает исходное разрешение крупнейшего скана, не повышая его искусственно до 300 DPI. */
    public int scanDpi() {
        double area = getPage().getCropBox().getWidth() * getPage().getCropBox().getHeight();
        if (scanArea < area * .25 || !Double.isFinite(scanResolution)) return 300;
        return Math.max(150, Math.min(300, (int) Math.round(scanResolution / 25) * 25));
    }

    /** Учитывает размеры растра и длины его осей после преобразований вложенных форм. */
    private void observeResolution(PDImage image, Point2D a, Point2D b, Point2D c) {
        double width = a.distance(b), height = a.distance(c);
        double area = width * height;
        if (width > 0 && height > 0 && area > scanArea) {
            scanArea = area;
            scanResolution = Math.min(image.getWidth() * 72 / width, image.getHeight() * 72 / height);
        }
    }

    /** Создаёт обработчик графических операторов одной страницы. */
    public PageGraphics(PDPage page) { super(page); }

    /** Возвращает области фактически нарисованных растровых изображений. */
    public List<Box> images() { return List.copyOf(images); }

    /** Возвращает области значимых векторных контуров. */
    public List<Box> paths() { return List.copyOf(paths); }

    /** Возвращает прямые границы, пригодные для восстановления сетки таблицы. */
    List<Ruling> rulings() { return rulings.values(); }

    /** Учитывает матрицу текущего изображения, включая вложенные формы. */
    @Override public void drawImage(PDImage image) throws IOException {
        Matrix matrix = getGraphicsState().getCurrentTransformationMatrix();
        Point2D a = matrix.transformPoint(0, 0), b = matrix.transformPoint(1, 0);
        Point2D c = matrix.transformPoint(0, 1), d = matrix.transformPoint(1, 1);
        observeResolution(image, a, b, c);
        float minX = (float) Math.min(Math.min(a.getX(), b.getX()), Math.min(c.getX(), d.getX()));
        float maxX = (float) Math.max(Math.max(a.getX(), b.getX()), Math.max(c.getX(), d.getX()));
        float minY = (float) Math.min(Math.min(a.getY(), b.getY()), Math.min(c.getY(), d.getY()));
        float maxY = (float) Math.max(Math.max(a.getY(), b.getY()), Math.max(c.getY(), d.getY()));
        Box box = displayBox(getPage(), minX, minY, maxX, maxY);
        if (box.width() > 1 && box.height() > 1) images.add(box);
    }

    /** Переводит координаты PDF в координаты видимой повёрнутой страницы. */
    public static Box displayBox(PDPage page, float x0, float y0, float x1, float y1) {
        PDRectangle crop = page.getCropBox();
        x0 -= crop.getLowerLeftX();
        x1 -= crop.getLowerLeftX();
        y0 -= crop.getLowerLeftY();
        y1 -= crop.getLowerLeftY();
        return switch (Math.floorMod(page.getRotation(), 360)) {
            case 90 -> new Box(y0, x0, y1, x1);
            case 180 -> new Box(crop.getWidth() - x1, y0, crop.getWidth() - x0, y1);
            case 270 -> new Box(crop.getHeight() - y1, crop.getWidth() - x1,
                    crop.getHeight() - y0, crop.getWidth() - x0);
            default -> new Box(x0, crop.getHeight() - y1, x1, crop.getHeight() - y0);
        };
    }

    /** Сохраняет нарисованный контур, исключая заливку фона всей страницы. */
    private void painted(boolean filled, boolean stroked) {
        Rectangle2D b = path.getBounds2D();
        PDRectangle crop = getPage().getCropBox();
        boolean background = filled && rectangleOnly && b.getMinX() <= crop.getLowerLeftX()
                && b.getMinY() <= crop.getLowerLeftY() && b.getMaxX() >= crop.getUpperRightX()
                && b.getMaxY() >= crop.getUpperRightY();
        if (!background && (b.getWidth() > 10 || b.getHeight() > 10)) {
            paths.add(displayBox(getPage(), (float) b.getMinX(), (float) b.getMinY(),
                    (float) b.getMaxX(), (float) b.getMaxY()));
        }
        if (stroked) rulings.stroked(getPage(), path);
        else if (filled) rectangles.forEach(rulings::filled);
        endPath();
    }
    /** Добавляет прямоугольник в текущий контур и отмечает возможную заливку фона. */
    @Override public void appendRectangle(Point2D a, Point2D b, Point2D c, Point2D d) {
        rectangleOnly = path.getCurrentPoint() == null;
        if (a.getX() == b.getX() && b.getY() == c.getY() && c.getX() == d.getX() && d.getY() == a.getY()
                || a.getY() == b.getY() && b.getX() == c.getX() && c.getY() == d.getY() && d.getX() == a.getX()) {
            rectangles.add(displayBox(getPage(), (float) Math.min(a.getX(), c.getX()), (float) Math.min(a.getY(), c.getY()),
                    (float) Math.max(a.getX(), c.getX()), (float) Math.max(a.getY(), c.getY())));
        }
        path.moveTo(a.getX(), a.getY());
        path.lineTo(b.getX(), b.getY());
        path.lineTo(c.getX(), c.getY());
        path.lineTo(d.getX(), d.getY());
        path.closePath();
    }
    /** Начинает новый участок произвольного контура. */
    @Override public void moveTo(float x, float y) {
        rectangleOnly = false;
        path.moveTo(x, y);
    }
    /** Добавляет прямой отрезок к текущему контуру. */
    @Override public void lineTo(float x, float y) {
        rectangleOnly = false;
        path.lineTo(x, y);
    }
    /** Добавляет кривую Безье к текущему контуру. */
    @Override public void curveTo(float x1, float y1, float x2, float y2, float x3, float y3) {
        rectangleOnly = false;
        path.curveTo(x1, y1, x2, y2, x3, y3);
    }
    /** Возвращает последнюю точку текущего контура для PDFBox. */
    @Override public Point2D getCurrentPoint() { return path.getCurrentPoint(); }
    /** Замыкает текущий участок контура. */
    @Override public void closePath() { path.closePath(); }
    /** Сбрасывает контур, который не был нарисован. */
    @Override public void endPath() {
        path.reset();
        rectangles.clear();
        rectangleOnly = false;
    }
    /** Учитывает контур, нарисованный обводкой. */
    @Override public void strokePath() { painted(false, true); }
    /** Учитывает контур, нарисованный заливкой. */
    @Override public void fillPath(int windingRule) { painted(true, false); }
    /** Учитывает контур, нарисованный одновременно заливкой и обводкой. */
    @Override public void fillAndStrokePath(int windingRule) { painted(true, true); }
    /** Оставляет применение отсечения рендереру, экспортирующему видимые пиксели. */
    @Override public void clip(int windingRule) { /* Renderer applies clipping when exporting visible pixels. */ }
    /** Отмечает страницу с градиентной заливкой для сохранения её снимка. */
    @Override public void shadingFill(COSName shadingName) {
        PDRectangle r = getPage().getCropBox();
        paths.add(displayBox(getPage(), r.getLowerLeftX(), r.getLowerLeftY(), r.getUpperRightX(), r.getUpperRightY()));
    }
}
