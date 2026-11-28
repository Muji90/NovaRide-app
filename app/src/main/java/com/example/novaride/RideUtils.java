package com.example.novaride;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;

import com.google.android.gms.maps.model.BitmapDescriptor;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;

public final class RideUtils {

    public static final String DRIVER_NAME = "Alex";
    public static final String VEHICLE = "Tesla Model 3 • White";
    public static final String PLATE = "ABC-1234";
    public static final String RATING = "4.9 ★";

    private static final double AVG_SPEED_KMH = 45.0;

    private RideUtils() { }

    public static double distanceKm(LatLng start, LatLng end) {
        double earthRadius = 6371.0;
        double latDistance = Math.toRadians(end.latitude - start.latitude);
        double lngDistance = Math.toRadians(end.longitude - start.longitude);

        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(start.latitude)) * Math.cos(Math.toRadians(end.latitude))
                * Math.sin(lngDistance / 2) * Math.sin(lngDistance / 2);

        return earthRadius * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public static int etaMinutes(double distanceKm) {
        return Math.max(1, (int) Math.round((distanceKm / AVG_SPEED_KMH) * 60));
    }

    // simulated starting point for the driver, a few km from pickup
    public static LatLng driverStart(LatLng pickup) {
        return new LatLng(pickup.latitude + 0.025, pickup.longitude - 0.025);
    }

    public static LatLng interpolate(LatLng from, LatLng to, double fraction) {
        return new LatLng(
                from.latitude + (to.latitude - from.latitude) * fraction,
                from.longitude + (to.longitude - from.longitude) * fraction);
    }

    // white circle with a car emoji, used as the map marker
    public static BitmapDescriptor carIcon(Context context) {
        int size = NovaRideUI.dp(context, 44);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG);
        circle.setColor(Color.WHITE);
        circle.setShadowLayer(6, 0, 2, Color.argb(90, 0, 0, 0));
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 6, circle);

        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(4);
        ring.setColor(NovaRideUI.TEAL);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 6, ring);

        Paint emoji = new Paint(Paint.ANTI_ALIAS_FLAG);
        emoji.setTextSize(size * 0.5f);
        emoji.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = emoji.getFontMetrics();
        canvas.drawText("🚗", size / 2f, size / 2f - (fm.ascent + fm.descent) / 2, emoji);

        return BitmapDescriptorFactory.fromBitmap(bmp);
    }

    // uses the driver's saved photo if they have one, otherwise their initial
    public static Bitmap avatarFor(Context context, int sizePx, String name, String photoBase64) {
        Bitmap photo = PhotoUtils.fromBase64(photoBase64);
        if (photo != null) return PhotoUtils.circle(photo, sizePx);
        return driverAvatar(context, sizePx, name);
    }

    public static Bitmap driverAvatar(Context context, int sizePx) {
        return driverAvatar(context, sizePx, DRIVER_NAME);
    }

    // round driver photo from res/drawable/driver_photo, or the first letter of the name if there is no photo
    public static Bitmap driverAvatar(Context context, int sizePx, String name) {
        String initial = (name == null || name.trim().isEmpty())
                ? "D" : name.trim().substring(0, 1).toUpperCase();

        Bitmap out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        int resId = context.getResources().getIdentifier("driver_photo", "drawable", context.getPackageName());
        Bitmap photo = resId != 0 ? BitmapFactory.decodeResource(context.getResources(), resId) : null;

        if (photo != null) {
            BitmapShader shader = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float scale = (float) sizePx / Math.min(photo.getWidth(), photo.getHeight());
            Matrix m = new Matrix();
            m.setScale(scale, scale);
            m.postTranslate((sizePx - photo.getWidth() * scale) / 2f, (sizePx - photo.getHeight() * scale) / 2f);
            shader.setLocalMatrix(m);
            paint.setShader(shader);
            canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, paint);
        } else {
            paint.setColor(NovaRideUI.TEAL);
            canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, paint);

            Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
            text.setColor(Color.WHITE);
            text.setTextSize(sizePx * 0.45f);
            text.setFakeBoldText(true);
            text.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = text.getFontMetrics();
            canvas.drawText(initial, sizePx / 2f, sizePx / 2f - (fm.ascent + fm.descent) / 2, text);
        }
        return out;
    }
}