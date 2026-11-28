// ============================================================================
// RideUtils.java  -  RIDE MATH + MAP DRAWING HELPERS
// ----------------------------------------------------------------------------
// Shared static helper methods used by DriverActivity and MapActivity:
// - distanceKm()   Haversine formula: distance between two GPS points
// - etaMinutes()   ETA from distance at an assumed 45 km/h average speed
// - driverStart()  fake starting point for the simulated driver
// - interpolate()  point a fraction of the way between two points (animation
//                  and simulation steps)
// - carIcon()      car marker image for Google Maps
// - avatarFor()    driver avatar: real photo (Base64) or first-letter circle
// Q: "How do you calculate distance / ETA?" -> Haversine + 45 km/h.
// ============================================================================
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

    // Default/fallback driver values (used only if no real driver data exists).
    // The real name/vehicle/plate come from the driver's Firestore profile.
    public static final String DRIVER_NAME = "Alex";
    public static final String VEHICLE = "Tesla Model 3 • White";
    public static final String PLATE = "ABC-1234";
    public static final String RATING = "4.9 ★";

    // Assumed average city driving speed for the ETA estimate.
    private static final double AVG_SPEED_KMH = 45.0;

    // Utility class - private constructor, all methods static.
    private RideUtils() { }

    // ===== HAVERSINE FORMULA =====
    // Straight-line ("as the crow flies") distance on a sphere in km.
    // It accounts for the Earth being round, unlike simple Pythagoras.
    public static double distanceKm(LatLng start, LatLng end) {
        // Mean radius of the Earth in km.
        double earthRadius = 6371.0;

        // Differences in latitude and longitude, converted from degrees to radians
        // (Java's sin/cos use radians).
        double latDistance = Math.toRadians(end.latitude - start.latitude);
        double lngDistance = Math.toRadians(end.longitude - start.longitude);

        // "a" = square of half the chord length between the points.
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(start.latitude)) * Math.cos(Math.toRadians(end.latitude))
                * Math.sin(lngDistance / 2) * Math.sin(lngDistance / 2);

        // c = 2 * atan2(sqrt(a), sqrt(1-a)) is the angle; distance = R * c.
        return earthRadius * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    // ETA minutes = distance / speed * 60, rounded, minimum 1 minute.
    public static int etaMinutes(double distanceKm) {
        return Math.max(1, (int) Math.round((distanceKm / AVG_SPEED_KMH) * 60));
    }

    // Adding/subtracting 0.025 degrees puts the driver roughly 3 km away from the
    // pickup (north-west), so there is a visible drive to the pickup.
    // simulated starting point for the driver, a few km from pickup
    public static LatLng driverStart(LatLng pickup) {
        return new LatLng(pickup.latitude + 0.025, pickup.longitude - 0.025);
    }

    // ===== LINEAR INTERPOLATION =====
    // fraction 0.0 -> "from", 1.0 -> "to", 0.5 -> halfway.
    // DriverActivity uses this to compute each simulation step (step / steps),
    // and MapActivity uses it in the ValueAnimator for the smooth car slide.
    public static LatLng interpolate(LatLng from, LatLng to, double fraction) {
        return new LatLng(
                from.latitude + (to.latitude - from.latitude) * fraction,
                from.longitude + (to.longitude - from.longitude) * fraction);
    }

    // Builds a Bitmap in code (no image file needed) and turns it into a
    // BitmapDescriptor, which is what a Google Maps Marker uses as its icon.
    // white circle with a car emoji, used as the map marker
    public static BitmapDescriptor carIcon(Context context) {
        // dp -> pixels so the icon is the same size on every screen density.
        int size = NovaRideUI.dp(context, 44);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        // White circle with a soft shadow.
        Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG);
        circle.setColor(Color.WHITE);
        circle.setShadowLayer(6, 0, 2, Color.argb(90, 0, 0, 0));
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 6, circle);

        // Teal outline ring (brand colour).
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(4);
        ring.setColor(NovaRideUI.TEAL);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 6, ring);

        // Car emoji drawn in the centre; FontMetrics is used to centre it vertically.
        Paint emoji = new Paint(Paint.ANTI_ALIAS_FLAG);
        emoji.setTextSize(size * 0.5f);
        emoji.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = emoji.getFontMetrics();
        canvas.drawText("🚗", size / 2f, size / 2f - (fm.ascent + fm.descent) / 2, emoji);

        // Convert the Bitmap to a marker icon.
        return BitmapDescriptorFactory.fromBitmap(bmp);
    }

    // Called by MapActivity / DriverProfileActivity. photoBase64 comes from
    // Firestore users/{uid}.driverPhoto.
    // uses the driver's saved photo if they have one, otherwise their initial
    public static Bitmap avatarFor(Context context, int sizePx, String name, String photoBase64) {
        // Decode the Base64 string; if it works, crop it into a circle.
        Bitmap photo = PhotoUtils.fromBase64(photoBase64);
        if (photo != null) return PhotoUtils.circle(photo, sizePx);

        // No photo saved -> draw the default avatar.
        return driverAvatar(context, sizePx, name);
    }

    // Overload: uses the default name "Alex".
    public static Bitmap driverAvatar(Context context, int sizePx) {
        return driverAvatar(context, sizePx, DRIVER_NAME);
    }

    // round driver photo from res/drawable/driver_photo, or the first letter of the name if there is no photo
    public static Bitmap driverAvatar(Context context, int sizePx, String name) {
        // First letter of the name in upper case, or "D" if there is no name.
        String initial = (name == null || name.trim().isEmpty())
                ? "D" : name.trim().substring(0, 1).toUpperCase();

        // Empty square bitmap we draw onto with a Canvas.
        Bitmap out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Optional bundled image res/drawable/driver_photo (0 if it doesn't exist).
        int resId = context.getResources().getIdentifier("driver_photo", "drawable", context.getPackageName());
        Bitmap photo = resId != 0 ? BitmapFactory.decodeResource(context.getResources(), resId) : null;

        // Photo exists -> draw it centre-cropped inside a circle (same as
        // PhotoUtils.circle).
        if (photo != null) {
            BitmapShader shader = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float scale = (float) sizePx / Math.min(photo.getWidth(), photo.getHeight());
            Matrix m = new Matrix();
            m.setScale(scale, scale);
            m.postTranslate((sizePx - photo.getWidth() * scale) / 2f, (sizePx - photo.getHeight() * scale) / 2f);
            shader.setLocalMatrix(m);
            paint.setShader(shader);
            canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, paint);

        // No photo -> teal circle with the white initial in the middle.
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