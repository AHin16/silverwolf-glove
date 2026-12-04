package com.silverwolf.glove;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final int BACKGROUND = 0xff101019;
    private static final int SURFACE = 0xff1b1a28;
    private static final int BORDER = 0xff37334a;
    private static final int TEXT = 0xfffaf5ff;
    private static final int MUTED = 0xffc3bed6;
    private static final int ACCENT = 0xffc4b3ff;
    private static final int CYAN = 0xff9de8f4;
    private static final int MATCH = FrameLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = FrameLayout.LayoutParams.WRAP_CONTENT;

    private TextView gameStatus;
    private Button openGame;
    private Switch moduleSwitch;
    private TextView moduleSummary;
    private TextView restartNote;
    private SharedPreferences moduleSettings;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);

        ScrollView screen = new ScrollView(this);
        screen.setBackgroundColor(BACKGROUND);
        screen.setFillViewport(true);
        screen.setClipToPadding(false);
        screen.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            }
            return insets;
        });

        FrameLayout column = new FrameLayout(this);
        screen.addView(column, new ScrollView.LayoutParams(MATCH, WRAP));
        LinearLayout content = vertical();
        FrameLayout.LayoutParams contentParams = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        contentParams.setMargins(dp(18), dp(16), dp(18), dp(16));
        column.addView(content, contentParams);
        FrameLayout artwork = hero();
        LinearLayout.LayoutParams artworkParams = new LinearLayout.LayoutParams(MATCH, dp(232));
        content.addView(artwork, artworkParams);
        column.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left == oldRight - oldLeft) return;
            int width = Math.min(dp(600), Math.max(1, right - left - dp(36)));
            if (contentParams.width != width) {
                contentParams.width = width;
                content.setLayoutParams(contentParams);
            }
            int artworkHeight = Math.max(dp(140), Math.round(width * 9f / 16f));
            if (artworkParams.height != artworkHeight) {
                artworkParams.height = artworkHeight;
                artwork.setLayoutParams(artworkParams);
            }
        });

        addGameCard(content);
        addControlsCard(content);
        TextView version = label(versionLabel(), 12, MUTED, false);
        version.setGravity(Gravity.CENTER);
        add(content, version, 16);
        setContentView(screen);
    }

    @Override protected void onResume() {
        super.onResume();
        try {
            moduleSettings = ModuleSettings.open(this);
        } catch (SecurityException error) {
            moduleSettings = null;
        }
        refreshModuleSwitch();
        PackageManager packages = getPackageManager();
        try {
            String version = packages.getPackageInfo(StarRailClient.PACKAGE_NAME, 0).versionName;
            boolean supported = StarRailClient.SUPPORTED_VERSION.equals(version);
            gameStatus.setText(supported ? getString(R.string.game_supported, version) :
                    getString(R.string.game_unsupported, version == null ? getString(R.string.game_version_unknown) : version,
                            StarRailClient.SUPPORTED_VERSION));
            gameStatus.setTextColor(supported ? CYAN : MUTED);
            openGame.setEnabled(true);
        } catch (PackageManager.NameNotFoundException error) {
            gameStatus.setText(R.string.game_missing);
            gameStatus.setTextColor(MUTED);
            openGame.setEnabled(false);
        }
        openGame.setAlpha(openGame.isEnabled() ? 1f : .5f);
    }

    private FrameLayout hero() {
        FrameLayout hero = new FrameLayout(this);
        hero.setBackground(panel(SURFACE, 24, BORDER));
        hero.setClipToOutline(true);

        ImageView artwork = new ImageView(this);
        artwork.setImageResource(R.drawable.silverwolf_cover);
        artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artwork.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        hero.addView(artwork, new FrameLayout.LayoutParams(MATCH, MATCH));

        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[] {0xff141021, 0xb5161027, 0x05161027}));
        hero.addView(scrim, new FrameLayout.LayoutParams(MATCH, dp(126), Gravity.BOTTOM));

        LinearLayout title = vertical();
        title.setPadding(dp(20), 0, dp(20), dp(18));
        title.addView(label(getString(R.string.game_edition), 13, CYAN, true));
        TextView name = label(getString(R.string.app_name), 30, TEXT, true);
        if (Build.VERSION.SDK_INT >= 28) name.setAccessibilityHeading(true);
        add(title, name, 4);
        hero.addView(title, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM));
        return hero;
    }

    private void addGameCard(LinearLayout content) {
        LinearLayout card = card();
        card.addView(heading(R.string.game_status));
        gameStatus = label("", 15, MUTED, false);
        add(card, gameStatus, 6);
        openGame = button(R.string.open_game, ACCENT, 0xff221737, 0);
        openGame.setOnClickListener(view -> openGame());
        add(card, openGame, 16);
        Button setup = button(R.string.setup, SURFACE, ACCENT, BORDER);
        setup.setOnClickListener(view -> new AlertDialog.Builder(this)
                .setTitle(R.string.setup).setMessage(R.string.setup_steps)
                .setPositiveButton(R.string.done, null).show());
        add(card, setup, 8);
        add(card, label(getString(R.string.setup_hint), 13, MUTED, false), 10);
        add(content, card, 14);
    }

    private void addControlsCard(LinearLayout content) {
        LinearLayout card = card();
        card.addView(heading(R.string.controls));
        moduleSwitch = new Switch(this);
        moduleSwitch.setText(R.string.module_switch);
        moduleSwitch.setTextColor(TEXT);
        moduleSwitch.setTextSize(16);
        moduleSwitch.setMinHeight(dp(48));
        moduleSwitch.setSaveEnabled(false);
        add(card, moduleSwitch, 4);
        moduleSummary = label("", 14, MUTED, false);
        add(card, moduleSummary, 2);
        restartNote = label(getString(R.string.module_restart), 13, MUTED, false);
        add(card, restartNote, 4);
        addControl(card, R.string.pc_title, R.string.pc_help);
        addControl(card, R.string.world_title, R.string.world_help);
        addControl(card, R.string.cursor_title, R.string.cursor_help);
        addControl(card, R.string.dialogue_title, R.string.dialogue_help);
        add(content, card, 12);
    }

    private void refreshModuleSwitch() {
        moduleSwitch.setOnCheckedChangeListener(null);
        boolean available = moduleSettings != null;
        boolean enabled = available && moduleSettings.getBoolean(ModuleSettings.ENABLED, ModuleSettings.DEFAULT_ENABLED);
        moduleSwitch.setEnabled(available);
        moduleSwitch.setChecked(enabled);
        moduleSummary.setText(!available ? R.string.module_settings_unavailable :
                enabled ? R.string.module_enabled : R.string.module_disabled);
        restartNote.setVisibility(available ? View.VISIBLE : View.GONE);
        if (available) moduleSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!moduleSettings.edit().putBoolean(ModuleSettings.ENABLED, checked).commit()) {
                Toast.makeText(this, R.string.module_save_failed, Toast.LENGTH_SHORT).show();
            }
            refreshModuleSwitch();
        });
    }

    private void addControl(LinearLayout card, int title, int detail) {
        add(card, label(getString(title), 15, TEXT, true), 12);
        add(card, label(getString(detail), 14, MUTED, false), 3);
    }

    private void openGame() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(StarRailClient.PACKAGE_NAME);
        if (launch != null) {
            try {
                startActivity(launch);
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) {
            }
        }
        Toast.makeText(this, R.string.open_failed, Toast.LENGTH_SHORT).show();
    }

    private String versionLabel() {
        String version = getString(R.string.game_version_unknown);
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        return getString(R.string.version_label, version, StarRailClient.SUPPORTED_VERSION);
    }

    private TextView heading(int title) {
        TextView view = label(getString(title), 19, TEXT, true);
        if (Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
        return view;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setLineSpacing(dp(2), 1);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private Button button(int title, int fill, int text, int border) {
        Button view = new Button(this);
        view.setText(title);
        view.setTextSize(15);
        view.setTextColor(text);
        view.setLetterSpacing(0);
        view.setAllCaps(false);
        view.setElevation(0);
        view.setStateListAnimator(null);
        view.setMinHeight(dp(48));
        view.setPadding(dp(12), dp(8), dp(12), dp(8));
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x32ffffff), panel(fill, 13, border), null));
        return view;
    }

    private LinearLayout card() {
        LinearLayout card = vertical();
        card.setBackground(panel(SURFACE, 19, BORDER));
        card.setPadding(dp(16), dp(14), dp(16), dp(15));
        return card;
    }

    private LinearLayout vertical() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private GradientDrawable panel(int fill, int radius, int border) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radius));
        if (border != 0) drawable.setStroke(dp(1), border);
        return drawable;
    }

    private void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, WRAP);
        params.topMargin = dp(top);
        parent.addView(child, params);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
