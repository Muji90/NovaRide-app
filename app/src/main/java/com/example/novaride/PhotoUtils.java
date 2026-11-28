// ============================================================================
// PhotoUtils.java  -  PHOTO HELPER (CAMERA / GALLERY IMAGES)
// ----------------------------------------------------------------------------
// Converts photos so they can be saved in Firestore as TEXT (Base64).
// Why? Firebase Storage needs the paid Blaze plan, so instead we:
//   1) shrink the photo (scaleDown)  2) compress to JPEG
//   3) encode the bytes as a Base64 string  4) save the string in Firestore.
// Sizes used in the app: driver profile 320 px, car 640 px, licence 1024 px.
// Firestore documents are limited to 1 MB, which is why we shrink first.
// Q: "Where are the driver photos stored?" -> As Base64 strings in Firestore
// (users/{uid}: driverPhoto, carPhoto; driverVerification/{uid}: licence).
// ============================================================================
package com.example.novaride;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.net.Uri;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

// photos are shrunk and stored as Base64 text in Firestore, so no Firebase Storage is needed
public final class PhotoUtils {

    private PhotoUtils() { }

    // Bitmap -> Base64 String.  maxSide = longest side in px, quality = JPEG 0-100.
    public static String toBase64(Bitmap src, int maxSide, int quality) {
        Bitmap small = scaleDown(src, maxSide);

        // Compress the bitmap into JPEG bytes in memory.
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        small.compress(Bitmap.CompressFormat.JPEG, quality, out);

        // NO_WRAP = one long line without line breaks (clean string for Firestore).
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    // Base64 String -> Bitmap (used to DISPLAY photos read from Firestore).
    // Returns null if there is no photo or the data is broken.
    public static Bitmap fromBase64(String data) {
        if (data == null || data.isEmpty()) return null;
        try {
            byte[] bytes = Base64.decode(data, Base64.NO_WRAP);
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (Exception e) {
            return null;
        }
    }

    // Shrinks a bitmap so its longest side is at most maxSide, keeping the
    // aspect ratio. If it's already small enough, return it unchanged.
    public static Bitmap scaleDown(Bitmap src, int maxSide) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (Math.max(w, h) <= maxSide) return src;
        float scale = (float) maxSide / Math.max(w, h);
        return Bitmap.createScaledBitmap(src, Math.round(w * scale), Math.round(h * scale), true);
    }

    // Crops a bitmap into a circle (round profile pictures).
    public static Bitmap circle(Bitmap src, int sizePx) {
        Bitmap out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        // BitmapShader paints with the image; the Matrix scales and centres it so
        // the image fills the circle (centre-crop).
        BitmapShader shader = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float scale = (float) sizePx / Math.min(src.getWidth(), src.getHeight());
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate((sizePx - src.getWidth() * scale) / 2f, (sizePx - src.getHeight() * scale) / 2f);
        shader.setLocalMatrix(m);
        paint.setShader(shader);

        // Draw a circle filled with the photo.
        canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, paint);
        return out;
    }

    // reads a gallery image without loading a huge full-size bitmap into memory
    // Used when a photo is picked from the GALLERY (GetContent returns a Uri).
    // Gallery photos can be huge (12+ MP) and could crash with OutOfMemory, so:
    public static Bitmap loadFromUri(Context context, Uri uri, int maxSide) {
        try {
            // Pass 1: inJustDecodeBounds = true reads ONLY the width/height, no pixels.
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }

            // Find a power-of-2 sample size (1,2,4,8...) that brings the image near
            // maxSide. inSampleSize=4 loads 1/4 width and 1/4 height (1/16 memory).
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2;

            // Pass 2: actually decode the pixels at the reduced size, then scale exactly.
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                Bitmap bmp = BitmapFactory.decodeStream(in, null, opts);
                return bmp == null ? null : scaleDown(bmp, maxSide);
            }

        // Any error (bad file, no permission) -> return null; caller shows a message.
        } catch (Exception e) {
            return null;
        }
    }
}