package com.darkwolf.os;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Pure Canvas vector icons (SF Symbols / Apple TV inspired) so Android 9 never renders
 * missing Unicode tofu boxes (like ⏻ on slimBOXtv Roboto font).
 */
public class VectorIcons {

    public static final int POWER         = 1;
    public static final int GEAR          = 2;
    public static final int REFRESH       = 3;
    public static final int SEARCH        = 4;
    public static final int HEART_OUTLINE = 5;
    public static final int HEART_FILLED  = 6;
    public static final int SLIDERS       = 7;
    public static final int NO_ANIME      = 8;
    public static final int STAR_FILLED   = 9;
    public static final int SPARKLE       = 10;

    public static IconDrawable create(int type, int sizePx, int color) {
        return new IconDrawable(type, sizePx, color);
    }

    public static class IconDrawable extends Drawable {
        private final int type;
        private final int sizePx;
        private int color;
        private final Paint strokePaint;
        private final Paint fillPaint;

        public IconDrawable(int type, int sizePx, int color) {
            this.type = type;
            this.sizePx = sizePx;
            this.color = color;

            strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);

            fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            fillPaint.setStyle(Paint.Style.FILL);
        }

        public void setIconColor(int newColor) {
            if (this.color != newColor) {
                this.color = newColor;
                invalidateSelf();
            }
        }

        @Override
        public int getIntrinsicWidth() {
            return sizePx;
        }

        @Override
        public int getIntrinsicHeight() {
            return sizePx;
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;

            float w = b.width();
            float h = b.height();
            float cx = b.left + w * 0.5f;
            float cy = b.top + h * 0.5f;
            float s = Math.min(w, h);
            float sw = Math.max(2f, s * 0.115f);

            strokePaint.setColor(color);
            strokePaint.setStrokeWidth(sw);
            fillPaint.setColor(color);

            switch (type) {
                case POWER: {
                    float r = s * 0.36f;
                    RectF arc = new RectF(cx - r, cy - r + s * 0.03f, cx + r, cy + r + s * 0.03f);
                    c.drawArc(arc, -58f, 296f, false, strokePaint);
                    c.drawLine(cx, cy - r - s * 0.06f, cx, cy + s * 0.02f, strokePaint);
                    break;
                }
                case GEAR: {
                    float innerR = s * 0.15f;
                    float outerR = s * 0.31f;
                    c.drawCircle(cx, cy, innerR, strokePaint);
                    c.drawCircle(cx, cy, outerR, strokePaint);
                    for (int i = 0; i < 8; i++) {
                        double ang = Math.toRadians(i * 45.0);
                        float x1 = cx + (float) Math.cos(ang) * (outerR - sw * 0.2f);
                        float y1 = cy + (float) Math.sin(ang) * (outerR - sw * 0.2f);
                        float x2 = cx + (float) Math.cos(ang) * (s * 0.43f);
                        float y2 = cy + (float) Math.sin(ang) * (s * 0.43f);
                        c.drawLine(x1, y1, x2, y2, strokePaint);
                    }
                    break;
                }
                case REFRESH: {
                    float r = s * 0.34f;
                    RectF arc = new RectF(cx - r, cy - r, cx + r, cy + r);
                    c.drawArc(arc, 35f, 285f, false, strokePaint);
                    // Arrowhead at top-right (-40 deg)
                    double rad = Math.toRadians(-40.0);
                    float ax = cx + (float) Math.cos(rad) * r;
                    float ay = cy + (float) Math.sin(rad) * r;
                    float wing = s * 0.17f;
                    c.drawLine(ax, ay, ax - wing, ay - wing * 0.15f, strokePaint);
                    c.drawLine(ax, ay, ax + wing * 0.12f, ay + wing, strokePaint);
                    break;
                }
                case SEARCH: {
                    float r = s * 0.27f;
                    float ox = cx - s * 0.06f;
                    float oy = cy - s * 0.06f;
                    c.drawCircle(ox, oy, r, strokePaint);
                    float lx = ox + r * 0.72f;
                    float ly = oy + r * 0.72f;
                    c.drawLine(lx, ly, cx + s * 0.38f, cy + s * 0.38f, strokePaint);
                    break;
                }
                case HEART_OUTLINE:
                case HEART_FILLED: {
                    Path p = buildHeartPath(cx, cy, s * 0.82f);
                    if (type == HEART_FILLED) {
                        c.drawPath(p, fillPaint);
                    } else {
                        c.drawPath(p, strokePaint);
                    }
                    break;
                }
                case SLIDERS: {
                    float left = cx - s * 0.38f;
                    float right = cx + s * 0.38f;
                    float y1 = cy - s * 0.25f;
                    float y2 = cy;
                    float y3 = cy + s * 0.25f;
                    float knobR = s * 0.095f;

                    c.drawLine(left, y1, right, y1, strokePaint);
                    c.drawCircle(cx - s * 0.12f, y1, knobR, fillPaint);

                    c.drawLine(left, y2, right, y2, strokePaint);
                    c.drawCircle(cx + s * 0.16f, y2, knobR, fillPaint);

                    c.drawLine(left, y3, right, y3, strokePaint);
                    c.drawCircle(cx - s * 0.06f, y3, knobR, fillPaint);
                    break;
                }
                case NO_ANIME: {
                    float r = s * 0.37f;
                    c.drawCircle(cx, cy, r, strokePaint);
                    float d = r * 0.707f;
                    c.drawLine(cx - d, cy - d, cx + d, cy + d, strokePaint);
                    break;
                }
                case STAR_FILLED: {
                    Path star = new Path();
                    float outer = s * 0.44f;
                    float inner = s * 0.19f;
                    for (int i = 0; i < 10; i++) {
                        double ang = Math.toRadians(-90 + i * 36);
                        float rad = (i % 2 == 0) ? outer : inner;
                        float px = cx + (float) Math.cos(ang) * rad;
                        float py = cy + (float) Math.sin(ang) * rad;
                        if (i == 0) star.moveTo(px, py);
                        else star.lineTo(px, py);
                    }
                    star.close();
                    c.drawPath(star, fillPaint);
                    break;
                }
                case SPARKLE: {
                    // 4-point diamond star with smooth concave waist + tiny accent sparkle at top-right
                    Path sp = buildFourPointSparkle(cx - s * 0.05f, cy + s * 0.04f, s * 0.44f);
                    c.drawPath(sp, fillPaint);
                    Path mini = buildFourPointSparkle(cx + s * 0.30f, cy - s * 0.28f, s * 0.17f);
                    c.drawPath(mini, fillPaint);
                    break;
                }
            }
        }

        private Path buildFourPointSparkle(float x, float y, float r) {
            Path p = new Path();
            float k = r * 0.22f;
            p.moveTo(x, y - r);
            p.quadTo(x + k, y - k, x + r, y);
            p.quadTo(x + k, y + k, x, y + r);
            p.quadTo(x - k, y + k, x - r, y);
            p.quadTo(x - k, y - k, x, y - r);
            p.close();
            return p;
        }

        private Path buildHeartPath(float cx, float cy, float size) {
            Path p = new Path();
            float half = size * 0.5f;
            float topY = cy - half * 0.32f;
            float botY = cy + half * 0.80f;
            p.moveTo(cx, botY);
            p.cubicTo(cx - half * 1.15f, cy + half * 0.10f,
                      cx - half * 0.95f, cy - half * 0.85f,
                      cx, topY);
            p.cubicTo(cx + half * 0.95f, cy - half * 0.85f,
                      cx + half * 1.15f, cy + half * 0.10f,
                      cx, botY);
            p.close();
            return p;
        }

        @Override
        public void setAlpha(int alpha) {
            strokePaint.setAlpha(alpha);
            fillPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            strokePaint.setColorFilter(colorFilter);
            fillPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
