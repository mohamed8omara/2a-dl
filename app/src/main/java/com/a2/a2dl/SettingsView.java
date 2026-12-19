package com.a2.a2dl;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;

/**
 * The settings screen, built from rows: a section title outside, one card per section, and rows
 * separated by a hairline with a tinted circular icon, a title, a value and a chevron — or a switch
 * for the rows that are on or off.
 */
public final class SettingsView {

    /** What the rows read and what they call when tapped. */
    public interface Host {
        String valueTheme();

        String valueConcurrency();

        String valueSpeedLimit();

        String valueSaveLocation();

        String valueEngine();

        String valueConnections();

        String valueCookies();

        String valueAbout();

        boolean wifiOnly();

        boolean sponsorBlock();

        void onSponsorBlock(boolean value);

        String valueSponsorCategories();

        void onSponsorCategories();

        String valueSponsorCache();

        boolean foldersByType();

        void onTheme();

        void onConcurrency();

        void onSpeedLimit();

        void onSaveLocation();

        void onEngine();

        void onConnections();

        void onCookies();

        void onAbout();

        void onDiag();

        void onWifiOnly(boolean value);

        void onFoldersByType(boolean value);

        String valueUpdate();

        void onCheckUpdates();

        boolean autoUpdate();

        void onAutoUpdate(boolean value);
    }

    /** A row that is on or off. */
    public interface Toggle {
        boolean value();

        void set(boolean value);
    }

    private SettingsView() {
    }

    public static void build(Context context, LinearLayout container, Host host) {
        if (container == null || host == null) return;
        container.removeAllViews();

        section(context, container, R.string.section_download);
        MaterialCardView download = card(context);
        LinearLayout rows = rows(download);
        row(context, rows, R.drawable.ic_folder, R.color.brand,
                R.string.settings_folder, 0, host.valueSaveLocation(), true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onSaveLocation();
                    }
                }, null);
        divider(context, rows);
        row(context, rows, R.drawable.ic_layers, R.color.warn,
                R.string.settings_concurrency, 0, host.valueConcurrency(), true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onConcurrency();
                    }
                }, null);
        divider(context, rows);
        row(context, rows, R.drawable.ic_speed, R.color.ok,
                R.string.settings_limit, 0, host.valueSpeedLimit(), true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onSpeedLimit();
                    }
                }, null);
        divider(context, rows);
        row(context, rows, R.drawable.ic_folder, R.color.text_muted,
                R.string.settings_folders, R.string.settings_folders_hint, null, false,
                null, new Toggle() {
                    @Override
                    public boolean value() {
                        return host.foldersByType();
                    }

                    @Override
                    public void set(boolean value) {
                        host.onFoldersByType(value);
                    }
                });
        divider(context, rows);
        row(context, rows, R.drawable.ic_wifi, R.color.brand,
                R.string.settings_wifi_only, R.string.settings_wifi_only_hint, null, false,
                null, new Toggle() {
                    @Override
                    public boolean value() {
                        return host.wifiOnly();
                    }

                    @Override
                    public void set(boolean value) {
                        host.onWifiOnly(value);
                    }
                });
        container.addView(download);

        section(context, container, R.string.section_video);
        MaterialCardView video = card(context);
        LinearLayout videoRows = rows(video);
        row(context, videoRows, R.drawable.ic_nav_settings, R.color.brand,
                R.string.settings_engine, 0, host.valueEngine(), true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onEngine();
                    }
                }, null);
        container.addView(video);

        section(context, container, R.string.section_playback);
        MaterialCardView playback = card(context);
        LinearLayout playbackRows = rows(playback);
        row(context, playbackRows, R.drawable.ic_skip, R.color.brand,
                R.string.sb_toggle, R.string.sb_toggle_hint, null, false,
                null, new Toggle() {
                    @Override
                    public boolean value() {
                        return host.sponsorBlock();
                    }

                    @Override
                    public void set(boolean value) {
                        host.onSponsorBlock(value);
                    }
                });
        divider(context, playbackRows);
        row(context, playbackRows, R.drawable.ic_layers, R.color.warn,
                R.string.sb_categories, 0, host.valueSponsorCategories(), true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onSponsorCategories();
                    }
                }, null);
        divider(context, playbackRows);
        row(context, playbackRows, R.drawable.ic_folder, R.color.text_muted,
                R.string.sb_cache_title, 0, host.valueSponsorCache(), false, null, null);
        container.addView(playback);

        section(context, container, R.string.section_look);
        MaterialCardView look = card(context);
        LinearLayout lookRows = rows(look);
        row(context, lookRows, R.drawable.ic_moon, R.color.text_muted,
                R.string.settings_theme, 0, host.valueTheme(), true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onTheme();
                    }
                }, null);
        container.addView(look);

        section(context, container, R.string.section_browser);
        MaterialCardView browser = card(context);
        LinearLayout browserRows = rows(browser);
        row(context, browserRows, R.drawable.ic_nav_browse, R.color.ok,
                R.string.cookies_title, 0, host.valueCookies(), true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onCookies();
                    }
                }, null);
        divider(context, browserRows);
        row(context, browserRows, R.drawable.ic_plug, R.color.warn,
                R.string.settings_connections, 0, host.valueConnections(), true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onConnections();
                    }
                }, null);
        container.addView(browser);

        section(context, container, R.string.section_updates);
        MaterialCardView updates = card(context);
        LinearLayout updateRows = rows(updates);
        row(context, updateRows, R.drawable.ic_info, R.color.brand,
                R.string.settings_check_updates, R.string.settings_check_updates_hint,
                host.valueUpdate(), true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onCheckUpdates();
                    }
                }, null);
        divider(context, updateRows);
        row(context, updateRows, R.drawable.ic_info, R.color.text_muted,
                R.string.settings_auto_update, R.string.settings_auto_update_hint, null, false,
                null, new Toggle() {
                    @Override
                    public boolean value() {
                        return host.autoUpdate();
                    }

                    @Override
                    public void set(boolean value) {
                        host.onAutoUpdate(value);
                    }
                });
        container.addView(updates);

        section(context, container, R.string.section_about);
        MaterialCardView about = card(context);
        LinearLayout aboutRows = rows(about);
        row(context, aboutRows, R.drawable.ic_info, R.color.text_muted,
                R.string.about_title, 0, host.valueAbout(), true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onAbout();
                    }
                }, null);
        divider(context, aboutRows);
        row(context, aboutRows, R.drawable.ic_pulse, R.color.danger,
                R.string.diag_title, 0, null, true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onDiag();
                    }
                }, null);
        container.addView(about);
    }

    private static void section(Context context, LinearLayout container, int titleRes) {
        TextView title = new TextView(context);
        title.setText(titleRes);
        title.setTextSize(13f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(context.getColor(R.color.text_muted));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(context, 14);
        params.bottomMargin = dp(context, 6);
        params.setMarginStart(dp(context, 4));
        title.setLayoutParams(params);
        container.addView(title);
    }

    private static MaterialCardView card(Context context) {
        MaterialCardView card = new MaterialCardView(context);
        card.setCardElevation(0f);
        card.setRadius(dp(context, 20));
        card.setCardBackgroundColor(context.getColor(R.color.surface));
        card.setStrokeColor(context.getColor(R.color.hairline));
        card.setStrokeWidth(dp(context, 1));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        card.setLayoutParams(params);
        return card;
    }

    private static LinearLayout rows(MaterialCardView card) {
        LinearLayout rows = new LinearLayout(card.getContext());
        rows.setOrientation(LinearLayout.VERTICAL);
        card.addView(rows, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return rows;
    }

    private static void divider(Context context, LinearLayout rows) {
        View line = new View(context);
        line.setBackgroundColor(context.getColor(R.color.hairline));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 1)));
        params.setMarginStart(dp(context, 64));
        line.setLayoutParams(params);
        rows.addView(line);
    }

    /**
     * One row. A row with a switch ignores its click listener for the switch itself, and a row
     * without a value shows no value.
     */
    private static void row(Context context, LinearLayout rows, int iconRes, int tintRes,
                            int titleRes, int descRes, String value, boolean chevron,
                            View.OnClickListener click, final Toggle toggle) {
        View view = LayoutInflater.from(context).inflate(R.layout.view_setting_row, rows, false);
        ImageView icon = view.findViewById(R.id.row_icon);
        View chip = view.findViewById(R.id.row_icon_chip);
        TextView title = view.findViewById(R.id.row_title);
        TextView desc = view.findViewById(R.id.row_desc);
        TextView valueView = view.findViewById(R.id.row_value);
        ImageView chevronView = view.findViewById(R.id.row_chevron);
        MaterialSwitch toggleView = view.findViewById(R.id.row_switch);

        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(context.getColor(tintRes)));
        chip.setBackgroundTintList(ColorStateList.valueOf(withAlpha(context.getColor(tintRes))));
        title.setText(titleRes);
        if (descRes != 0) {
            desc.setText(descRes);
            desc.setVisibility(View.VISIBLE);
        }
        if (value != null && !value.isEmpty()) {
            valueView.setText(value);
            valueView.setVisibility(View.VISIBLE);
        } else {
            valueView.setVisibility(View.GONE);
        }
        chevronView.setVisibility(chevron ? View.VISIBLE : View.GONE);

        if (toggle != null) {
            final MaterialSwitch control = toggleView;
            control.setVisibility(View.VISIBLE);
            // Off is the theme's neutral, on is our red: the off state must not read as disabled.
            int[][] states = new int[][]{
                    new int[]{android.R.attr.state_checked},
                    new int[]{}
            };
            control.setTrackTintList(new ColorStateList(states, new int[]{
                    context.getColor(R.color.brand), context.getColor(R.color.switch_off_track)}));
            control.setThumbTintList(new ColorStateList(states, new int[]{
                    context.getColor(R.color.brand_text), context.getColor(R.color.switch_off_thumb)}));
            chevronView.setVisibility(View.GONE);
            valueView.setVisibility(View.GONE);
            control.setChecked(toggle.value());
            control.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(android.widget.CompoundButton button, boolean value) {
                    toggle.set(value);
                }
            });
            view.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    control.toggle();
                }
            });
            rows.addView(view);
            return;
        }

        if (click != null) view.setOnClickListener(click);
        rows.addView(view);
    }

    private static int withAlpha(int color) {
        return (color & 0x00FFFFFF) | 0x26000000;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
