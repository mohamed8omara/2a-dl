package com.a2.a2dl;

import android.app.Activity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.List;

/**
 * The tabs sheet: one card per open tab with its icon, title and domain, an X to close it,
 * «إغلاق الكل» and «+ تبويب جديد».
 *
 * <p>Shared by the browser screen, which is the only place tabs are shown now.
 */
public final class TabsSheet {

    /** What the sheet asks its screen to do. */
    public interface Host {
        void onOpen(String url);

        void onNewTab();

        void onCloseAll();
    }

    private TabsSheet() {
    }

    public static void show(final Activity activity, final Host host) {
        try {
            final BottomSheetDialog sheet = new BottomSheetDialog(activity);
            View view = activity.getLayoutInflater().inflate(R.layout.sheet_tabs, null);
            sheet.setContentView(view);
            final LinearLayout list = view.findViewById(R.id.tabs_list);
            final List<Tabs.Tab> tabs = Tabs.all(activity);
            final int active = Tabs.active(activity);

            if (tabs.isEmpty()) {
                TextView empty = new TextView(activity);
                empty.setText(R.string.browser_tabs_empty);
                empty.setPadding(0, dp(activity, 12), 0, dp(activity, 12));
                list.addView(empty);
            }

            for (int i = 0; i < tabs.size(); i++) {
                final int index = i;
                final Tabs.Tab tab = tabs.get(i);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setBackgroundResource(R.drawable.row_card);
                row.setPadding(dp(activity, 12), dp(activity, 10),
                        dp(activity, 8), dp(activity, 10));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                params.bottomMargin = dp(activity, 8);
                row.setLayoutParams(params);

                ImageView icon = new ImageView(activity);
                icon.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 28), dp(activity, 28)));
                Favicons.load(activity, tab.url, icon);
                row.addView(icon);

                LinearLayout text = new LinearLayout(activity);
                text.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                textParams.setMarginStart(dp(activity, 10));
                text.setLayoutParams(textParams);

                TextView title = new TextView(activity);
                title.setText(tab.title);
                title.setTextDirection(View.TEXT_DIRECTION_LOCALE);
                title.setMaxLines(1);
                title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                text.addView(title);

                TextView meta = new TextView(activity);
                meta.setText(index == active
                        ? tab.host() + " · " + activity.getString(R.string.protect_site_on)
                        : tab.host());
                meta.setMaxLines(1);
                meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
                meta.setTextSize(12f);
                meta.setTextColor(activity.getColor(R.color.text_muted));
                text.addView(meta);
                row.addView(text);

                ImageView close = new ImageView(activity);
                close.setImageResource(R.drawable.ic_close);
                close.setColorFilter(activity.getColor(R.color.text_muted));
                close.setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 8), dp(activity, 8));
                close.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Tabs.close(activity, index);
                        sheet.dismiss();
                        show(activity, host);
                        host.onCloseAll();
                    }
                });
                row.addView(close);

                row.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Tabs.setActive(activity, index);
                        sheet.dismiss();
                        host.onOpen(tab.url);
                    }
                });
                list.addView(row);
            }

            view.findViewById(R.id.tabs_close_all).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Tabs.closeAll(activity);
                    sheet.dismiss();
                    host.onCloseAll();
                }
            });
            view.findViewById(R.id.tabs_new).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    sheet.dismiss();
                    host.onNewTab();
                }
            });
            sheet.show();
        } catch (Throwable tr) {
            Diag.log(activity, "tabs sheet failed: " + tr.getClass().getSimpleName());
        }
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
