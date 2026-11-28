// ============================================================================
// GoogleLikeMapView.java  -  CUSTOM-DRAWN DECORATIVE MAP (CANVAS)
// ----------------------------------------------------------------------------
// A custom View that DRAWS a map-looking picture (land, water, parks, roads,
// labels, zoom buttons, car markers) using Canvas and Paint.
// It is NOT the real Google Map. It's used on the rider Home screen as a
// decorative preview. The REAL maps (MapActivity, DriverActivity) use the
// Google Maps SDK (MapView + GoogleMap).
// Q: "How did you make a custom view?" -> extend View and override onDraw();
// Android calls onDraw whenever the view needs to be painted, and we draw
// shapes with Canvas methods (drawRect, drawPath, drawLine, drawCircle...).
// All positions are fractions of width/height (e.g. w * 0.5f) so the drawing
// scales to any screen size.
// ============================================================================
package com.example.novaride;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

public class GoogleLikeMapView extends View {
    // One reusable Paint (brush settings: colour, style, stroke width...).
    // ANTI_ALIAS_FLAG smooths the edges.
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    // false = show nearby cars + user dot; true = show a trip route.
    private boolean showTripRoute;

    // Constructor overloads: default is "no route".
    public GoogleLikeMapView(Context context) {
        this(context, false);
    }

    public GoogleLikeMapView(Context context, boolean showTripRoute) {
        super(context);
        this.showTripRoute = showTripRoute;
    }

    // invalidate() tells Android to redraw the view (calls onDraw again).
    public void setShowTripRoute(boolean showTripRoute) {
        this.showTripRoute = showTripRoute;
        invalidate();
    }

    // ===== onDraw: called by Android to paint the view =====
    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        float r = NovaRideUI.dp(getContext(), 20);

        // Clip to a rounded rectangle so the map has rounded corners.
        // canvas.save() / restore() undo the clip afterwards.
        // Clip to rounded map card.
        Path clip = new Path();
        clip.addRoundRect(new RectF(0, 0, w, h), r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);

        // Draw the layers from bottom to top (like a painter).
        drawLandAndWater(canvas, w, h);
        drawParks(canvas, w, h);
        drawRoads(canvas, w, h);
        drawLabels(canvas, w, h);
        drawControls(canvas);

        // Mode-dependent overlay.
        if (showTripRoute) {
            drawTripRoute(canvas, w, h);
        } else {
            drawNearbyDrivers(canvas, w, h);
            drawUserDot(canvas, w, h);
        }

        canvas.restore();

        // Thin grey border around the rounded map.
        // Rounded border.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(NovaRideUI.dp(getContext(), 1));
        p.setColor(Color.rgb(222, 232, 235));
        canvas.drawRoundRect(new RectF(0, 0, w, h), r, r, p);
    }

    // Background land colour + a lake (filled Path with bezier curves) and a
    // river (thick stroked Path).
    private void drawLandAndWater(Canvas c, int w, int h) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.rgb(239, 243, 240));
        c.drawRect(0, 0, w, h, p);

        // Lake/river areas similar to a real map.
        Path water = new Path();
        water.moveTo(w * 0.60f, 0);
        water.cubicTo(w * 0.80f, h * 0.10f, w * 0.78f, h * 0.30f, w, h * 0.36f);
        water.lineTo(w, h);
        water.lineTo(w * 0.76f, h);
        water.cubicTo(w * 0.63f, h * 0.74f, w * 0.54f, h * 0.54f, w * 0.57f, h * 0.34f);
        water.cubicTo(w * 0.59f, h * 0.22f, w * 0.54f, h * 0.10f, w * 0.60f, 0);
        p.setColor(Color.rgb(178, 222, 235));
        c.drawPath(water, p);

        Path river = new Path();
        river.moveTo(0, h * 0.70f);
        river.cubicTo(w * 0.25f, h * 0.61f, w * 0.40f, h * 0.70f, w * 0.60f, h * 0.60f);
        river.cubicTo(w * 0.74f, h * 0.52f, w * 0.83f, h * 0.50f, w, h * 0.53f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(NovaRideUI.dp(getContext(), 26));
        p.setColor(Color.rgb(165, 214, 232));
        c.drawPath(river, p);
        p.setStyle(Paint.Style.FILL);
    }

    // Green rounded rectangles = parks.
    private void drawParks(Canvas c, int w, int h) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.rgb(203, 232, 197));
        c.drawRoundRect(new RectF(w * 0.05f, h * 0.07f, w * 0.28f, h * 0.24f), 24, 24, p);
        c.drawRoundRect(new RectF(w * 0.18f, h * 0.76f, w * 0.52f, h * 0.96f), 24, 24, p);
        c.drawRoundRect(new RectF(w * 0.63f, h * 0.40f, w * 0.92f, h * 0.56f), 24, 24, p);
    }

    // White street grid lines, then thick yellow/red "major roads", then grey
    // secondary roads on top.
    private void drawRoads(Canvas c, int w, int h) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);

        // Small street grid.
        p.setColor(Color.WHITE);
        p.setStrokeWidth(NovaRideUI.dp(getContext(), 8));
        for (int y = NovaRideUI.dp(getContext(), 45); y < h; y += NovaRideUI.dp(getContext(), 54)) {
            c.drawLine(0, y, w, y - NovaRideUI.dp(getContext(), 18), p);
        }
        for (int x = NovaRideUI.dp(getContext(), 40); x < w; x += NovaRideUI.dp(getContext(), 62)) {
            c.drawLine(x, 0, x + NovaRideUI.dp(getContext(), 30), h, p);
        }

        // Major roads.
        p.setStrokeWidth(NovaRideUI.dp(getContext(), 18));
        p.setColor(Color.rgb(249, 208, 126));
        c.drawLine(-20, h * 0.40f, w + 30, h * 0.32f, p);
        c.drawLine(w * 0.28f, -20, w * 0.70f, h + 40, p);

        p.setStrokeWidth(NovaRideUI.dp(getContext(), 5));
        p.setColor(Color.rgb(224, 138, 149));
        c.drawLine(-20, h * 0.42f, w + 30, h * 0.34f, p);
        c.drawLine(w * 0.30f, -20, w * 0.72f, h + 40, p);

        // Secondary roads on top.
        p.setStrokeWidth(NovaRideUI.dp(getContext(), 5));
        p.setColor(Color.rgb(220, 225, 226));
        c.drawLine(0, h * 0.18f, w * 0.78f, h * 0.08f, p);
        c.drawLine(w * 0.08f, h * 0.92f, w, h * 0.78f, p);
        c.drawLine(w * 0.02f, h * 0.60f, w * 0.82f, h * 0.52f, p);
    }

    // Fake place-name labels drawn as text.
    private void drawLabels(Canvas c, int w, int h) {
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextSize(NovaRideUI.dp(getContext(), 13));
        p.setColor(Color.rgb(95, 108, 117));
        c.drawText("Ontario", w * 0.08f, h * 0.18f, p);
        c.drawText("Toronto", w * 0.70f, h * 0.50f, p);
        c.drawText("Oshawa", w * 0.59f, h * 0.25f, p);
        c.drawText("Lake Shore Blvd", w * 0.34f, h * 0.36f, p);
        c.drawText("Downtown", w * 0.12f, h * 0.83f, p);
        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(NovaRideUI.dp(getContext(), 11));
        p.setColor(Color.rgb(120, 135, 145));
        c.drawText("University Ave", w * 0.42f, h * 0.68f, p);
    }

    // Fake zoom +/- buttons in the top-left corner (just drawn, not clickable).
    private void drawControls(Canvas c) {
        int left = NovaRideUI.dp(getContext(), 12);
        int top = NovaRideUI.dp(getContext(), 12);
        int size = NovaRideUI.dp(getContext(), 35);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        c.drawRoundRect(new RectF(left, top, left + size, top + size * 2), 6, 6, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(Color.rgb(207, 214, 219));
        c.drawRoundRect(new RectF(left, top, left + size, top + size * 2), 6, 6, p);
        c.drawLine(left, top + size, left + size, top + size, p);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(NovaRideUI.dp(getContext(), 22));
        p.setColor(Color.rgb(35, 45, 55));
        c.drawText("+", left + size / 2f, top + NovaRideUI.dp(getContext(), 24), p);
        c.drawText("–", left + size / 2f, top + size + NovaRideUI.dp(getContext(), 24), p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    // Three fake nearby-car markers.
    private void drawNearbyDrivers(Canvas c, int w, int h) {
        drawCarMarker(c, w * 0.26f, h * 0.32f);
        drawCarMarker(c, w * 0.71f, h * 0.22f);
        drawCarMarker(c, w * 0.82f, h * 0.62f);
    }

    // "You are here" dot: transparent teal halo + teal dot + white centre.
    private void drawUserDot(Canvas c, int w, int h) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(70, 0, 184, 169));
        c.drawCircle(w * 0.50f, h * 0.52f, NovaRideUI.dp(getContext(), 18), p);
        p.setColor(NovaRideUI.TEAL);
        c.drawCircle(w * 0.50f, h * 0.52f, NovaRideUI.dp(getContext(), 9), p);
        p.setColor(Color.WHITE);
        c.drawCircle(w * 0.50f, h * 0.52f, NovaRideUI.dp(getContext(), 3), p);
    }

    // Sample route: white outline then teal line on top, with pickup (red),
    // destination (blue) and car markers.
    private void drawTripRoute(Canvas c, int w, int h) {
        Path route = new Path();
        route.moveTo(w * 0.25f, h * 0.72f);
        route.cubicTo(w * 0.30f, h * 0.55f, w * 0.48f, h * 0.52f, w * 0.56f, h * 0.42f);
        route.cubicTo(w * 0.63f, h * 0.32f, w * 0.69f, h * 0.28f, w * 0.78f, h * 0.20f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(NovaRideUI.dp(getContext(), 13));
        p.setColor(Color.WHITE);
        c.drawPath(route, p);
        p.setStrokeWidth(NovaRideUI.dp(getContext(), 8));
        p.setColor(NovaRideUI.TEAL);
        c.drawPath(route, p);

        drawPickupMarker(c, w * 0.25f, h * 0.72f);
        drawDestinationMarker(c, w * 0.78f, h * 0.20f);
        drawCarMarker(c, w * 0.56f, h * 0.42f);
    }

    // Car marker: white circle + teal circle + small car-shaped symbol.
    private void drawCarMarker(Canvas c, float x, float y) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        c.drawCircle(x, y, NovaRideUI.dp(getContext(), 18), p);
        p.setColor(NovaRideUI.TEAL_DARK);
        c.drawCircle(x, y, NovaRideUI.dp(getContext(), 12), p);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(NovaRideUI.dp(getContext(), 16));
        c.drawText("▰", x, y + NovaRideUI.dp(getContext(), 6), p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    // Red pickup marker.
    private void drawPickupMarker(Canvas c, float x, float y) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        c.drawCircle(x, y, NovaRideUI.dp(getContext(), 17), p);
        p.setColor(Color.rgb(234, 67, 53));
        c.drawCircle(x, y, NovaRideUI.dp(getContext(), 10), p);
    }

    // Blue destination marker.
    private void drawDestinationMarker(Canvas c, float x, float y) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        c.drawCircle(x, y, NovaRideUI.dp(getContext(), 17), p);
        p.setColor(Color.rgb(66, 133, 244));
        c.drawCircle(x, y, NovaRideUI.dp(getContext(), 10), p);
    }
}
