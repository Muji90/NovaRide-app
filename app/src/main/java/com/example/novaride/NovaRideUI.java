package com.example.novaride;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class NovaRideUI {
    public static final int TEAL = Color.rgb(0, 184, 169);
    public static final int TEAL_DARK = Color.rgb(0, 150, 138);
    public static final int DARK = Color.rgb(14, 18, 22);
    public static final int CARD_DARK = Color.rgb(54, 54, 57);
    public static final int TEXT = Color.rgb(34, 42, 53);
    public static final int MUTED = Color.rgb(120, 131, 145);
    public static final int LIGHT_BG = Color.rgb(244, 248, 250);

    public static int dp(Context c, int value) {
        return (int) (value * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static ScrollView scrollRoot(Context context, boolean dark) {
        ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(dark ? DARK : LIGHT_BG);
        return scrollView;
    }

    public static LinearLayout root(Context context, boolean dark) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(context, 22), dp(context, 28), dp(context, 22), dp(context, 22));
        layout.setBackgroundColor(dark ? DARK : LIGHT_BG);
        return layout;
    }

    public static LinearLayout root(Context context) {
        return root(context, false);
    }

    public static TextView appName(Context context, boolean dark) {
        TextView title = new TextView(context);
        title.setText("NovaRide");
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(dark ? Color.WHITE : TEXT);
        title.setGravity(Gravity.LEFT);
        title.setPadding(0, 0, 0, dp(context, 8));
        return title;
    }

    public static TextView logo(Context context) {
        TextView logo = new TextView(context);
        logo.setText("◆");
        logo.setTextSize(58);
        logo.setTextColor(TEAL);
        logo.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(context, 120), dp(context, 120));
        params.gravity = Gravity.CENTER_HORIZONTAL;
        params.setMargins(0, dp(context, 18), 0, dp(context, 10));
        logo.setLayoutParams(params);
        return logo;
    }

    public static TextView title(Context context, String text, int size) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(TEXT);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setGravity(Gravity.CENTER);
        view.setPadding(0, dp(context, 8), 0, dp(context, 6));
        return view;
    }

    public static TextView darkTitle(Context context, String text, int size) {
        TextView view = title(context, text, size);
        view.setTextColor(Color.WHITE);
        return view;
    }

    public static TextView subtitle(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(15);
        view.setTextColor(MUTED);
        view.setGravity(Gravity.CENTER);
        view.setPadding(0, 0, 0, dp(context, 20));
        return view;
    }

    public static TextView sectionText(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(15);
        view.setLineSpacing(dp(context, 3), 1.0f);
        view.setTextColor(TEXT);
        view.setPadding(0, dp(context, 6), 0, dp(context, 6));
        return view;
    }

    public static TextView mutedText(Context context, String text) {
        TextView view = sectionText(context, text);
        view.setTextColor(MUTED);
        return view;
    }

    public static EditText input(Context context, String hint) {
        EditText input = new EditText(context);
        input.setHint(hint);
        input.setTextSize(16);
        input.setSingleLine(true);
        input.setTextColor(TEXT);
        input.setHintTextColor(Color.rgb(150, 157, 166));
        input.setPadding(dp(context, 18), 0, dp(context, 18), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(context, 14));
        bg.setStroke(dp(context, 1), Color.rgb(221, 228, 236));
        input.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 58));
        params.setMargins(0, dp(context, 7), 0, dp(context, 10));
        input.setLayoutParams(params);
        return input;
    }

    public static EditText darkInput(Context context, String hint) {
        EditText input = input(context, hint);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.rgb(190, 190, 195));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.rgb(70, 70, 73));
        bg.setCornerRadius(dp(context, 8));
        bg.setStroke(dp(context, 1), Color.rgb(125, 125, 130));
        input.setBackground(bg);
        return input;
    }

    public static Button primaryButton(Context context, String text) {
        Button button = new Button(context);
        button.setText(text);
        button.setTextSize(15);
        button.setTextColor(Color.WHITE);
        button.setAllCaps(false);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(TEAL);
        bg.setCornerRadius(dp(context, 28));
        button.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 58));
        params.setMargins(0, dp(context, 10), 0, dp(context, 10));
        button.setLayoutParams(params);
        return button;
    }

    public static Button secondaryButton(Context context, String text) {
        Button button = new Button(context);
        button.setText(text);
        button.setTextSize(14);
        button.setTextColor(TEAL_DARK);
        button.setAllCaps(false);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(context, 24));
        bg.setStroke(dp(context, 1), Color.rgb(224, 229, 235));
        button.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 52));
        params.setMargins(0, dp(context, 6), 0, dp(context, 8));
        button.setLayoutParams(params);
        return button;
    }

    public static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(context, 18), dp(context, 18), dp(context, 18), dp(context, 18));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(context, 22));
        bg.setStroke(dp(context, 1), Color.rgb(226, 232, 240));
        card.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(context, 10), 0, dp(context, 14));
        card.setLayoutParams(params);
        return card;
    }

    public static LinearLayout darkCard(Context context) {
        LinearLayout card = card(context);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD_DARK);
        bg.setCornerRadius(dp(context, 7));
        bg.setStroke(dp(context, 1), Color.rgb(98, 98, 102));
        card.setBackground(bg);
        card.setPadding(dp(context, 20), dp(context, 20), dp(context, 20), dp(context, 20));
        return card;
    }

    public static TextView chip(Context context, String text) {
        TextView chip = new TextView(context);
        chip.setText(text);
        chip.setTextSize(13);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setTextColor(TEAL_DARK);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(context, 12), dp(context, 7), dp(context, 12), dp(context, 7));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.rgb(229, 252, 249));
        bg.setCornerRadius(dp(context, 20));
        chip.setBackground(bg);
        return chip;
    }

    public static LinearLayout row(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    public static View spacer(Context context, int heightDp) {
        View v = new View(context);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(context, heightDp)));
        return v;
    }
}
