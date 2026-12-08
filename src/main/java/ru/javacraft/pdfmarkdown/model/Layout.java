package ru.javacraft.pdfmarkdown.model;

import java.util.List;

public final class Layout {
    /** Запрещает создание контейнера геометрических моделей. */
    private Layout() { }

    public record Box(float left, float top, float right, float bottom) {
        /** Возвращает ширину области в PDF-пунктах. */
        public float width() { return right - left; }
        /** Возвращает высоту области в PDF-пунктах. */
        public float height() { return bottom - top; }
        /** Проверяет попадание точки с допуском на погрешность координат. */
        public boolean contains(float x, float y) {
            return x >= left - 1 && x <= right + 1 && y >= top - 1 && y <= bottom + 1;
        }
        /** Проверяет полное включение другой области. */
        public boolean contains(Box b) { return contains(b.left, b.top) && contains(b.right, b.bottom); }
        /** Проверяет центр символа по точной границе, не захватывая соседний текст. */
        public boolean containsCenter(Box b) {
            float x = (b.left + b.right) / 2, y = (b.top + b.bottom) / 2;
            return x >= left && x <= right && y >= top && y <= bottom;
        }
        /** Проверяет пересечение областей с ненулевой площадью. */
        public boolean intersects(Box b) {
            return right > b.left && b.right > left && bottom > b.top && b.bottom > top;
        }
        /** Возвращает минимальную область, охватывающую оба прямоугольника. */
        public Box union(Box b) {
            return new Box(Math.min(left, b.left), Math.min(top, b.top),
                    Math.max(right, b.right), Math.max(bottom, b.bottom));
        }
    }

    public record Glyph(String text, Box box, float size, float space, boolean bold, boolean italic, boolean mono) { }
    public record Link(Box box, String uri) { }
    public record Line(List<Glyph> glyphs, Box box, float size, boolean bold, boolean mono, String text) { }
    public record Block(Box box, String markdown, Kind kind) { }
    public enum Kind { LINE, TABLE, IMAGE }
    public record TableBlock(Box box, String markdown, boolean needsReview) { }
}
