/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.util.Pair;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.android.launcher3.model.data.ItemInfoWithIcon;
import com.android.launcher3.views.ActivityContext;

/** Creates plate-less glyph bitmaps for expanded home screen icons. */
public final class SuperIconGlyphRenderer {

    private static final int MIN_ALPHA = 40;
    private static final int COLOR_DISTANCE = 34;
    private static final float MIN_COVERAGE = 0.015f;
    private static final float MAX_COVERAGE = 0.72f;

    private SuperIconGlyphRenderer() { }

    @Nullable
    public static Bitmap createGlyph(Context context, ItemInfoWithIcon info, boolean themed,
            int targetSize, int backgroundColor) {
        if (themed) {
            return createThemedGlyph(context, info, targetSize, contrastColor(backgroundColor));
        }
        Bitmap extracted = extractGlyph(info.bitmap == null ? null : info.bitmap.icon,
                info.bitmap == null ? 0 : info.bitmap.color, targetSize);
        if (extracted != null) {
            return extracted;
        }
        return createThemedGlyph(context, info, targetSize, contrastColor(backgroundColor));
    }

    @Nullable
    public static Bitmap createShortcutGlyph(Context context, ItemInfoWithIcon info,
            boolean themed, int targetSize) {
        Bitmap glyph = createGlyph(context, info, themed, targetSize, Color.WHITE);
        if (glyph == null || themed) return glyph;
        if (isMostlyLightMonochrome(glyph)) {
            return tintBitmap(glyph, getAppColor(info));
        }
        return glyph;
    }

    private static boolean isMostlyLightMonochrome(Bitmap bitmap) {
        int[] pixels = new int[bitmap.getWidth() * bitmap.getHeight()];
        bitmap.getPixels(pixels, 0, bitmap.getWidth(), 0, 0,
                bitmap.getWidth(), bitmap.getHeight());
        long luminanceSum = 0;
        long saturationSum = 0;
        int count = 0;
        for (int color : pixels) {
            int alpha = Color.alpha(color);
            if (alpha < 40) continue;
            int r = Color.red(color);
            int g = Color.green(color);
            int b = Color.blue(color);
            luminanceSum += (long) (0.2126 * r + 0.7152 * g + 0.0722 * b) * alpha;
            saturationSum += (long) (Math.max(r, Math.max(g, b))
                    - Math.min(r, Math.min(g, b))) * alpha;
            count += alpha;
        }
        if (count == 0) return false;
        return luminanceSum / count > 170 && saturationSum / count < 36;
    }

    private static Bitmap tintBitmap(Bitmap source, int tint) {
        Bitmap result = Bitmap.createBitmap(source.getWidth(), source.getHeight(),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        paint.setColorFilter(new android.graphics.PorterDuffColorFilter(
                tint, PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(source, 0, 0, paint);
        return result;
    }

    @Nullable
    public static Bitmap renderFullIcon(@Nullable AdaptiveIconDrawable icon, int size) {
        if (icon == null || size <= 0) return null;
        try {
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            Rect previous = new Rect(icon.getBounds());
            icon.setBounds(0, 0, size, size);
            icon.draw(canvas);
            icon.setBounds(previous);
            return bitmap;
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    public static Bitmap createThemedGlyph(Context context, ItemInfoWithIcon info,
            int targetSize, int tint) {
        try {
            Pair<AdaptiveIconDrawable, Drawable> full = Utilities.getFullDrawable(
                    ActivityContext.lookupContext(context), info,
                    targetSize * 2, targetSize * 2, true);
            if (full == null || full.first == null) return null;
            return drawForeground(full.first.getForeground(), targetSize, tint);
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    public static Bitmap createThemedGlyph(@Nullable AdaptiveIconDrawable icon,
            int targetSize, int tint) {
        return icon == null ? null : drawForeground(icon.getForeground(), targetSize, tint);
    }

    @Nullable
    private static Bitmap drawForeground(@Nullable Drawable foreground, int size, int tint) {
        if (foreground == null || size <= 0) return null;
        try {
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            int fullSize = Math.round(size * 1.5f);
            int left = (size - fullSize) / 2;
            int top = (size - fullSize) / 2;
            foreground.setBounds(left, top, left + fullSize, top + fullSize);
            foreground.setTint(tint);
            foreground.setTintMode(PorterDuff.Mode.SRC_IN);
            foreground.draw(canvas);
            return bitmap;
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    public static Bitmap extractGlyph(@Nullable Bitmap source, int dominantColor, int targetSize) {
        if (source == null || source.isRecycled() || targetSize <= 0) return null;
        Bitmap working = source;
        try {
            if (source.getConfig() == Bitmap.Config.HARDWARE) {
                working = source.copy(Bitmap.Config.ARGB_8888, false);
            }
            if (working == null || working.isRecycled()) return null;

            int width = working.getWidth();
            int height = working.getHeight();
            if (width <= 0 || height <= 0) return null;

            int[] pixels = new int[width * height];
            working.getPixels(pixels, 0, width, 0, 0, width, height);

            int background = dominantColor;
            if (Color.alpha(background) == 0 || background == Color.TRANSPARENT) {
                background = sampleBorderColor(pixels, width, height);
            }
            int bgR = Color.red(background);
            int bgG = Color.green(background);
            int bgB = Color.blue(background);

            int[] output = new int[pixels.length];
            int minX = width;
            int minY = height;
            int maxX = -1;
            int maxY = -1;
            int count = 0;

            for (int y = 0; y < height; y++) {
                int row = y * width;
                for (int x = 0; x < width; x++) {
                    int color = pixels[row + x];
                    int alpha = Color.alpha(color);
                    if (alpha < MIN_ALPHA) continue;

                    int r = Color.red(color);
                    int g = Color.green(color);
                    int b = Color.blue(color);
                    int distance = Math.max(Math.abs(r - bgR),
                            Math.max(Math.abs(g - bgG), Math.abs(b - bgB)));
                    if (distance <= COLOR_DISTANCE) continue;

                    output[row + x] = color;
                    count++;
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }

            float coverage = count / (float) (width * height);
            if (count == 0 || coverage < MIN_COVERAGE || coverage > MAX_COVERAGE) {
                return null;
            }

            Bitmap full = Bitmap.createBitmap(output, width, height, Bitmap.Config.ARGB_8888);
            int croppedWidth = maxX - minX + 1;
            int croppedHeight = maxY - minY + 1;
            Bitmap cropped = Bitmap.createBitmap(full, minX, minY, croppedWidth, croppedHeight);
            if (cropped != full) full.recycle();

            Bitmap result = Bitmap.createBitmap(targetSize, targetSize,
                    Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(result);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            float scale = Math.min(targetSize / (float) croppedWidth,
                    targetSize / (float) croppedHeight);
            float drawWidth = croppedWidth * scale;
            float drawHeight = croppedHeight * scale;
            RectF dest = new RectF((targetSize - drawWidth) / 2f,
                    (targetSize - drawHeight) / 2f,
                    (targetSize + drawWidth) / 2f,
                    (targetSize + drawHeight) / 2f);
            canvas.drawBitmap(cropped, null, dest, paint);
            cropped.recycle();
            return result;
        } catch (Exception e) {
            return null;
        } finally {
            if (working != null && working != source) working.recycle();
        }
    }

    public static int getAppColor(ItemInfoWithIcon info) {
        if (info == null || info.bitmap == null) return 0xFF2B2B2B;
        int color = info.bitmap.color;
        if (Color.alpha(color) == 0 || color == Color.TRANSPARENT) {
            color = sampleBitmapColor(info.bitmap.icon);
        }
        return Color.alpha(color) == 0 || color == Color.TRANSPARENT ? 0xFF2B2B2B : color;
    }

    public static int contrastColor(int backgroundColor) {
        return ColorUtils.calculateLuminance(backgroundColor) < 0.55
                ? Color.WHITE : 0xFF1F1F1F;
    }

    public static int adjustForContrast(int backgroundColor, int foregroundColor) {
        double bgLum = ColorUtils.calculateLuminance(backgroundColor);
        double fgLum = ColorUtils.calculateLuminance(foregroundColor);
        if (Math.abs(bgLum - fgLum) >= 0.30) return backgroundColor;
        return ColorUtils.blendARGB(backgroundColor, bgLum < 0.5 ? Color.BLACK : Color.WHITE, 0.18f);
    }

    private static int sampleBitmapColor(@Nullable Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return Color.TRANSPARENT;
        Bitmap working = bitmap;
        try {
            if (bitmap.getConfig() == Bitmap.Config.HARDWARE) {
                working = bitmap.copy(Bitmap.Config.ARGB_8888, false);
            }
            if (working == null) return Color.TRANSPARENT;
            int width = working.getWidth();
            int height = working.getHeight();
            int[] pixels = new int[width * height];
            working.getPixels(pixels, 0, width, 0, 0, width, height);
            return sampleBorderColor(pixels, width, height);
        } catch (Exception e) {
            return Color.TRANSPARENT;
        } finally {
            if (working != bitmap) working.recycle();
        }
    }

    private static int sampleBorderColor(int[] pixels, int width, int height) {
        int insetX = Math.max(1, width / 16);
        int insetY = Math.max(1, height / 16);
        int[] samples = new int[32];
        int sampleCount = 0;
        for (int i = 0; i < 8; i++) {
            int x = insetX + (width - 2 * insetX) * i / 7;
            int y = insetY + (height - 2 * insetY) * i / 7;
            sampleCount = addSample(samples, sampleCount, pixels[y * width + insetX]);
            sampleCount = addSample(samples, sampleCount,
                    pixels[y * width + width - 1 - insetX]);
            sampleCount = addSample(samples, sampleCount, pixels[insetY * width + x]);
            sampleCount = addSample(samples, sampleCount,
                    pixels[(height - 1 - insetY) * width + x]);
        }
        if (sampleCount == 0) return Color.TRANSPARENT;

        int[] r = new int[sampleCount];
        int[] g = new int[sampleCount];
        int[] b = new int[sampleCount];
        for (int i = 0; i < sampleCount; i++) {
            r[i] = Color.red(samples[i]);
            g[i] = Color.green(samples[i]);
            b[i] = Color.blue(samples[i]);
        }
        java.util.Arrays.sort(r);
        java.util.Arrays.sort(g);
        java.util.Arrays.sort(b);
        int mid = sampleCount / 2;
        return Color.rgb(r[mid], g[mid], b[mid]);
    }

    private static int addSample(int[] samples, int count, int color) {
        if (Color.alpha(color) < 200 || count >= samples.length) return count;
        samples[count] = color;
        return count + 1;
    }
}
