package com.a2.a2dl;

import android.content.Context;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * The browser's start page: the shortcut grid, the recent visits and the blocked line.
 *
 * <p>Built here rather than in an XML layout because the browser screen draws it into a plain
 * container, and because the same three pieces have to look identical wherever they appear.
 */
public final class BrowserHome {

    /** What the home asks its screen to do. */
    public interface Host {
        void onOpen(String url);

        void onAddShortcut();

        void onAllVisits();

        void onClearVisits();

        void onForget(String url);
    }

    private static final int VISIT_CAP = 10;

    private BrowserHome() {
    }

    public static void render(Context context, LinearLayout column, Host host) {
        if (column == null) return;
        column.removeAllViews();
        BrowserStore.ensureDefaults(context);
        column.addView(sectionTitle(context, R.string.browser_shortcuts));
        column.addView(shortcutGrid(context, host));
        TextView hint = new TextView(context);
        hint.setText(R.string.browser_shortcuts_empty);
        hint.setTextSize(12f);
        hint.setTextColor(context.getColor(R.color.text_muted));
        hint.setPadding(0, dp(context, 6), dp(context, 4), 0);
        hint.setVisibility(BrowserStore.shortcuts(context).isEmpty() ? View.VISIBLE : View.GONE);
        column.addView(hint);
        column.addView(sectionTitle(context, R.string.browser_recent));
        column.addView(visits(context, host));
        column.addView(actions(context, host));
        column.addView(blockedLine(context));
    }

    private static TextView sectionTitle(Context context, int textRes) {
        TextView title = new TextView(context);
        title.setText(textRes);
        title.setTextSize(13f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(context.getColor(R.color.text_muted));
        title.setPadding(0, dp(context, 16), dp(context, 4), dp(context, 6));
        return title;
    }

    private static GridLayout shortcutGrid(Context context, final Host host) {
        GridLayout grid = new GridLayout(context);
        grid.setColumnCount(4);
        grid.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        List<BrowserStore.Entry> shortcuts = BrowserStore.shortcuts(context);
        for (final BrowserStore.Entry entry : shortcuts) {
            grid.addView(tile(context, entry.label(), entry.url, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    host.onOpen(entry.url);
                }
            }));
        }
        grid.addView(tile(context, context.getString(R.string.browser_shortcut_add), null,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onAddShortcut();
                    }
                }));
        return grid;
    }

    private static View tile(Context context, String label, String url,
                             View.OnClickListener click) {
        View tile = android.view.LayoutInflater.from(context)
                .inflate(R.layout.view_shortcut_tile, null, false);
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = 0;
        params.height = GridLayout.LayoutParams.WRAP_CONTENT;
        params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        params.setMargins(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4));
        tile.setLayoutParams(params);
        TextView text = tile.findViewById(R.id.tile_label);
        ImageView icon = tile.findViewById(R.id.tile_icon);
        text.setText(label);
        if (url == null) {
            icon.setImageResource(R.drawable.ic_plus);
            icon.setImageTintList(android.content.res.ColorStateList.valueOf(
                    context.getColor(R.color.brand)));
        } else {
            Favicons.load(context, url, icon);
        }
        tile.setOnClickListener(click);
        return tile;
    }

    private static LinearLayout visits(Context context, final Host host) {
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        List<Visits.Row> rows = Visits.collapse(BrowserStore.recent(context));
        long now = System.currentTimeMillis();
        for (int i = 0; i < Math.min(rows.size(), VISIT_CAP); i++) {
            list.addView(visitCard(context, rows.get(i), now, host));
        }
        if (rows.isEmpty()) {
            TextView empty = new TextView(context);
            empty.setText(R.string.browser_visits_empty);
            empty.setTextSize(13f);
            empty.setTextColor(context.getColor(R.color.text_muted));
            empty.setPadding(0, dp(context, 8), 0, dp(context, 8));
            list.addView(empty);
        }
        return list;
    }

    private static View visitCard(Context context, final Visits.Row row, long now,
                                  final Host host) {
        View card = android.view.LayoutInflater.from(context)
                .inflate(R.layout.view_visit_row, null, false);
        TextView title = card.findViewById(R.id.visit_title);
        TextView meta = card.findViewById(R.id.visit_meta);
        ImageView icon = card.findViewById(R.id.visit_icon);
        title.setText(row.title.isEmpty() ? row.host() : row.title);
        StringBuilder line = new StringBuilder(row.host());
        String ago = Visits.ago(row.at, now);
        if (!ago.isEmpty()) line.append(" · ").append(ago);
        String count = Visits.visits(row.count);
        if (!count.isEmpty()) line.append(" · ").append(count);
        meta.setText(line.toString());
        Favicons.load(context, row.url, icon);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.onOpen(row.url);
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                host.onForget(row.url);
                return true;
            }
        });
        return card;
    }

    private static LinearLayout actions(Context context, final Host host) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(context, 10), 0, 0);
        TextView all = new TextView(context);
        all.setText(R.string.browser_visits_all);
        all.setTextSize(13f);
        all.setTextColor(context.getColor(R.color.brand));
        all.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.onAllVisits();
            }
        });
        TextView clear = new TextView(context);
        clear.setText(R.string.browser_visits_clear);
        clear.setTextSize(13f);
        clear.setTextColor(context.getColor(R.color.text_muted));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clear.setLayoutParams(params);
        clear.setGravity(android.view.Gravity.END);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.onClearVisits();
            }
        });
        row.addView(all);
        row.addView(clear);
        return row;
    }

    private static TextView blockedLine(Context context) {
        TextView line = new TextView(context);
        int[] counts = Blocking.today(context);
        if (counts[0] + counts[1] + counts[2] == 0) {
            line.setText(R.string.browser_blocked_none);
        } else {
            line.setText(String.format(java.util.Locale.US,
                    context.getString(R.string.browser_blocked_here),
                    counts[0], counts[1], counts[2]));
        }
        line.setTextSize(12f);
        line.setTextColor(context.getColor(R.color.text_muted));
        line.setPadding(0, dp(context, 16), dp(context, 4), 0);
        return line;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
