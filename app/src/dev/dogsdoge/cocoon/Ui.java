// Modified for the Cocoon fork (RMX3562), 2026-12-14.
// SPDX-License-Identifier: GPL-3.0-or-later

package dev.dogsdoge.cocoon;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The one row-and-section kit the launcher, the console, the settings and the first-run
 * guide are built from, in the Google-native Material 3 dark look: a blue section label,
 * rows on black with 1dp dividers, text buttons and a filled accent pill. Colours come from
 * res/values/colors.xml and the sizes below; nothing here draws a colour of its own.
 *
 * The pieces the screens share: a section of rows ({@link #card}), a row ({@link #row}),
 * a line of a check ({@link #check}), a block of code ({@link #code}), a button
 * ({@link #button}), a bar of progress ({@link #progress}) and the bottom navigation
 * ({@link #navBar}). The first-run guide's own layout helpers ({@link #text},
 * {@link #paragraph}, {@link #label}) ride along, because the guide is nothing but these.
 */
final class Ui {
    /** The bottom navigation's three destinations, in bar order. */
    static final int NAV_HOME = 0, NAV_CONSOLE = 1, NAV_SETTINGS = 2;

    final Activity a;
    final int bg, card, line, textPrimary, textSecondary, accent, ok, info, warn, error, onAccent;
    private final int codeBg, navActive, navActiveText;
    /** How tall a row stands, and the pill's corner. */
    private final int rowHeight, pillRadius;

    Ui(Activity a) {
        this.a = a;
        bg = a.getColor(R.color.bg);
        card = a.getColor(R.color.card);
        line = a.getColor(R.color.line);
        textPrimary = a.getColor(R.color.text_primary);
        textSecondary = a.getColor(R.color.text_secondary);
        accent = a.getColor(R.color.accent);
        ok = a.getColor(R.color.ok);
        info = a.getColor(R.color.info);
        warn = a.getColor(R.color.warn);
        error = a.getColor(R.color.error);
        onAccent = a.getColor(R.color.on_accent);
        codeBg = a.getColor(R.color.code_bg);
        navActive = a.getColor(R.color.nav_active);
        navActiveText = a.getColor(R.color.nav_active_text);
        rowHeight = dp(56);
        pillRadius = dp(24);
    }

    int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, a.getResources().getDisplayMetrics()));
    }

    /** The medium weight Google uses for titles and section labels. */
    static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    /**
     * Keeps a page's single column to a comfortable width on a large screen: a list stretched
     * over a tablet reads worse than one with margins. Below that width nothing changes.
     */
    void column(LinearLayout body) {
        if (a.getResources().getConfiguration().screenWidthDp <= 600) return;
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(600),
                FrameLayout.LayoutParams.WRAP_CONTENT);
        p.gravity = Gravity.CENTER_HORIZONTAL;
        body.setLayoutParams(p);
    }

    /** The guide's words, for the device the app is now (Device.words). */
    CharSequence words(CharSequence s) {
        return Device.current(a).words(s);
    }

    // ---- text ----

    /** A plain label in the given size and colour. */
    TextView label(LinearLayout parent, CharSequence s, float sp, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        parent.addView(t);
        return t;
    }

    /** A line of the guide's prose, spaced from what is above it by {@code top}. */
    TextView text(LinearLayout parent, CharSequence s, float sp, int color, int top) {
        TextView t = new TextView(a);
        t.setText(words(s));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.2f);
        parent.addView(t, wrap(top));
        return t;
    }

    /** A grey paragraph under a section (the about and license pages). */
    void paragraph(LinearLayout parent, CharSequence s) {
        TextView t = label(parent, s, 14, textSecondary);
        t.setPadding(dp(16), dp(16), dp(16), 0);
    }

    // ---- sections and rows ----

    /** A section of rows, with a blue heading above it if one is given. Added to {@code body}. */
    LinearLayout card(LinearLayout body, String heading) {
        return card(body, heading, 0);
    }

    /**
     * The same section. {@code stroke} is kept for the start notice's call; the new style
     * draws no card, so the notice is a section of rows like any other.
     */
    LinearLayout card(LinearLayout body, String heading, int stroke) {
        if (heading != null) {
            TextView h = label(body, heading, 14, accent);
            h.setTypeface(medium());
            h.setPadding(dp(16), dp(24), dp(16), dp(4));
        }
        LinearLayout g = new LinearLayout(a);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(heading != null ? 4 : 20);
        body.addView(g, lp);
        return g;
    }

    /** A row of a section: its label, a line under it if given (returned, to change), a chevron and a tap. */
    TextView row(LinearLayout group, String label, String detail, View.OnClickListener click) {
        return row(group, label, detail, 0, click);
    }

    /** The same row with a 24dp leading icon (a drawable, tinted with the accent). */
    TextView row(LinearLayout group, String label, String detail, int iconRes, View.OnClickListener click) {
        separator(group);
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(8), dp(16), dp(8));
        r.setMinimumHeight(rowHeight);
        r.setBackground(pressed());
        if (click != null) r.setOnClickListener(click);
        if (iconRes != 0) {
            ImageView icon = icon(iconRes, accent);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(24), dp(24));
            ilp.rightMargin = dp(16);
            r.addView(icon, ilp);
        }
        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        label(texts, label, 16, textPrimary);
        TextView d = detail != null ? label(texts, detail, 14, textSecondary) : null;
        r.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        r.addView(chevron());
        group.addView(r);
        return d;
    }

    /**
     * A row that carries a view on its right instead of a chevron (a switch, a value): the
     * label on the left, the view on the right, the whole row tappable if asked.
     */
    void controlRow(LinearLayout group, String label, String detail, View control, View.OnClickListener click) {
        separator(group);
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(8), dp(16), dp(8));
        r.setMinimumHeight(rowHeight);
        if (click != null) {
            r.setBackground(pressed());
            r.setOnClickListener(click);
        }
        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        label(texts, label, 16, textPrimary);
        if (detail != null) label(texts, detail, 14, textSecondary);
        r.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        r.addView(control);
        group.addView(r);
    }

    /**
     * A row that is on or off: the label and its explanation on the left, a switch on the
     * right, and a tap anywhere on the row flipping it. What the settings use for a choice
     * with two states, instead of a row whose detail words change.
     */
    android.widget.Switch switchRow(LinearLayout group, String label, String detail, boolean on,
                                    android.widget.CompoundButton.OnCheckedChangeListener changed) {
        android.widget.Switch toggle = new android.widget.Switch(a);
        toggle.setChecked(on);
        toggle.setOnCheckedChangeListener(changed);
        controlRow(group, label, detail, toggle, v -> toggle.toggle());
        return toggle;
    }

    /** A grey note at the foot of a section: what applies at the next boot, a default, a caveat. */
    void footer(LinearLayout card, CharSequence note) {
        TextView t = label(card, note, 12, textSecondary);
        t.setPadding(dp(16), dp(4), dp(16), dp(12));
    }

    /** A line of a check: a mark in the colour of the verdict, what was checked, the finding. */
    void check(LinearLayout body, CharSequence label, String finding, int color) {
        LinearLayout row = new LinearLayout(a);
        TextView mark = new TextView(a);
        mark.setText(color == ok ? "✓" : color == error ? "✕" : color == info ? "i" : "!");
        mark.setTextColor(color);
        mark.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        mark.setTypeface(medium());
        mark.setMinWidth(dp(28));
        row.addView(mark);
        LinearLayout words = new LinearLayout(a);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView l = new TextView(a);
        l.setText(words(label));
        l.setTextColor(textPrimary);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        l.setTypeface(medium());
        words.addView(l);
        TextView f = new TextView(a);
        f.setText(words(finding));
        f.setTextColor(color == ok ? textSecondary : color);
        f.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        words.addView(f);
        row.addView(words, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        body.addView(row, wrap(dp(16)));
    }

    /**
     * A row of a section that says something rather than going somewhere: its label and a
     * line under it, with no chevron and nothing to tap (the start notice's "what to expect").
     */
    void noteRow(LinearLayout group, CharSequence title, CharSequence detail) {
        noteRow(group, title, detail, warn);
    }

    void noteRow(LinearLayout group, CharSequence title, CharSequence detail, int detailColor) {
        separator(group);
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(8), dp(16), dp(8));
        r.setMinimumHeight(rowHeight);
        TextView l = label(r, title, 16, textPrimary);
        l.setText(words(title));
        if (detail != null) {
            TextView d = label(r, detail, 14, detailColor);
            d.setText(words(detail));
        }
        group.addView(r);
    }

    /** A block of code: monospaced, selectable, on its own rounded #141414 surface. */
    TextView code(LinearLayout parent, String s) {
        TextView t = text(parent, s, 12, textPrimary, dp(8));
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        GradientDrawable g = new GradientDrawable();
        g.setColor(codeBg);
        g.setCornerRadius(dp(12));
        t.setBackground(g);
        t.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) t.getLayoutParams();
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        lp.bottomMargin = dp(12);
        return t;
    }

    /** A bar of progress, from 0 to 1000 (a permille), added to {@code parent}. */
    android.widget.ProgressBar progress(LinearLayout parent, int top) {
        android.widget.ProgressBar p = new android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        p.setMax(1000);
        p.setProgressTintList(ColorStateList.valueOf(accent));
        p.setProgressBackgroundTintList(ColorStateList.valueOf(line));
        parent.addView(p, wrap(top));
        return p;
    }

    // ---- buttons ----

    /** A text button: 48dp, 14sp medium words, the accent's colour, a rounded ripple. */
    Button button(LinearLayout parent, String label, View.OnClickListener click) {
        Button b = new Button(a);
        b.setText(words(label));
        b.setOnClickListener(click);
        textButton(b, accent);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        lp.rightMargin = dp(8);
        parent.addView(b, lp);
        return b;
    }

    /** The forward button: a filled accent pill with dark ink, 48dp tall, 24dp corners. */
    void primary(Button b) {
        b.setAllCaps(false);
        b.setTextColor(onAccent);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(medium());
        b.setBackground(filledPill(accent));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(48));
        b.setMinimumHeight(dp(48));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(24), 0, dp(24), 0);
        b.setGravity(Gravity.CENTER);
    }

    /** The back button: a text button in the secondary grey. */
    void flat(Button b) {
        textButton(b, textSecondary);
    }

    private void textButton(Button b, int color) {
        b.setAllCaps(false);
        b.setTextColor(color);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(medium());
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), null, null));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(48));
        b.setMinimumHeight(dp(48));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setGravity(Gravity.CENTER);
    }

    private Drawable filledPill(int fill) {
        GradientDrawable body = rounded(fill, pillRadius);
        GradientDrawable mask = rounded(Color.WHITE, pillRadius);
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), body, mask);
    }

    // ---- the bottom navigation ----

    /**
     * The Material 3 navigation bar: three equal items, each a 24dp icon over a 12sp label.
     * The active item's icon sits on a 56x32dp pill in the nav's blue and its words in the
     * pale blue; the bar has a hairline above it and stands 80dp. The caller adds it at the
     * bottom of its root. The active item does nothing; the home item returns to the
     * launcher with CLEAR_TOP so the stack cannot hold two of it.
     */
    View navBar(Activity activity, int current) {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        View top = new View(activity);
        top.setBackgroundColor(line);
        wrap.addView(top, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1));
        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(bg);
        bar.addView(navItem(activity, R.drawable.ic_home, R.string.home_tab_home, NAV_HOME, current),
                new LinearLayout.LayoutParams(0, dp(80), 1));
        bar.addView(navItem(activity, R.drawable.ic_console, R.string.home_tab_console, NAV_CONSOLE, current),
                new LinearLayout.LayoutParams(0, dp(80), 1));
        bar.addView(navItem(activity, R.drawable.ic_settings, R.string.home_tab_settings, NAV_SETTINGS, current),
                new LinearLayout.LayoutParams(0, dp(80), 1));
        wrap.addView(bar);
        return wrap;
    }

    private View navItem(final Activity activity, int iconRes, int labelRes, final int index, int current) {
        boolean active = index == current;
        int tint = active ? navActiveText : textSecondary;
        LinearLayout item = new LinearLayout(activity);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setBackground(pressed());
        item.setContentDescription(activity.getString(labelRes));

        FrameLayout pill = new FrameLayout(activity);
        if (active) pill.setBackground(rounded(navActive, dp(16)));
        ImageView icon = icon(iconRes, tint);
        pill.addView(icon, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(56), dp(32));
        plp.topMargin = dp(10);
        item.addView(pill, plp);

        TextView label = new TextView(activity);
        label.setText(labelRes);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        label.setTextColor(tint);
        label.setTypeface(medium());
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(4);
        item.addView(label, tlp);

        if (!active) {
            item.setOnClickListener(v -> {
                Class<?> target = index == NAV_HOME ? HomeActivity.class
                        : index == NAV_CONSOLE ? ConsoleActivity.class : SettingsActivity.class;
                Intent intent = new Intent(activity, target);
                if (index == NAV_HOME)
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                activity.startActivity(intent);
            });
        }
        return item;
    }

    /** A vector icon at its intrinsic 24dp, tinted the way the caller wants it. */
    ImageView icon(int res, int tint) {
        ImageView v = new ImageView(a);
        v.setImageResource(res);
        v.setColorFilter(tint, PorterDuff.Mode.SRC_IN);
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        return v;
    }

    // ---- the pieces both screens reach for ----

    /** A full-width layout parameter with a top margin. */
    LinearLayout.LayoutParams wrap(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = top;
        return lp;
    }

    /** The hairline above a row, inset from the section's edge, when it already has one. */
    private void separator(LinearLayout group) {
        if (group.getChildCount() == 0) return;
        View v = new View(a);
        v.setBackgroundColor(line);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1);
        lp.leftMargin = dp(16);
        group.addView(v, lp);
    }

    private TextView chevron() {
        TextView chevron = new TextView(a);
        chevron.setText("›");
        chevron.setTextSize(18);
        chevron.setTextColor(textSecondary);
        chevron.setPadding(dp(8), 0, 0, dp(2));
        // The row's own words say where it goes; the glyph itself is punctuation to a reader.
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return chevron;
    }

    /** The 10% white wash a tap leaves on a row or a nav item. */
    Drawable pressed() {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[] {android.R.attr.state_pressed}, new ColorDrawable(0x22FFFFFF));
        d.addState(new int[0], new ColorDrawable(Color.TRANSPARENT));
        return d;
    }

    private GradientDrawable rounded(int fill, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        return g;
    }

    // ---- the sheet (the install history, the guest quick actions) ----

    /**
     * The rounded sheet a dialog floats on: the card colour. The install history and the
     * guest quick actions both use this one, so the two read alike.
     */
    GradientDrawable sheet(int radius) {
        return glass(radius, card, card, line);
    }

    /** A rounded sheet of the two colours (top then bottom): a tile, a card, a dialog's back. */
    static GradientDrawable glass(int radius, int top, int bottom) {
        return glass(radius, top, bottom, 0x77ffffff);
    }

    private static GradientDrawable glass(int radius, int top, int bottom, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(top);
        if (stroke != 0) g.setStroke(1, stroke);
        return g;
    }

    /**
     * A single-choice list on the app's own dark card, its chosen item in the accent's
     * colour: what the settings' "rendering quality", "interface size" and GPU mode use,
     * instead of the system's light dialog.
     */
    void choose(CharSequence title, String[] labels, int checked, ChoiceChoice picked) {
        AlertDialog.Builder b = new AlertDialog.Builder(a, R.style.Idroid_Dialog);
        if (title != null) b.setTitle(title);
        b.setSingleChoiceItems(labels, checked, (dialog, which) -> {
            dialog.dismiss();
            picked.onChoice(which);
        });
        b.setNegativeButton(android.R.string.cancel, null);
        b.show();
    }

    interface ChoiceChoice {
        void onChoice(int which);
    }
}
