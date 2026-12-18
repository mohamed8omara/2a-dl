package com.a2.a2dl;

import android.app.Activity;
import android.view.View;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.Locale;

/**
 * The per-site protection sheet: what was blocked on this page, the three switches behind it,
 * the switch for this site alone, and the list-update row.
 *
 * <p>One implementation for the whole app, so the sheet behaves the same whether it is opened
 * from the browser screen or anywhere else.
 */
public final class ProtectionSheet {

    /** Called when a switch changed something the caller may need to redraw. */
    public interface OnChanged {
        void onChanged();
    }

    private ProtectionSheet() {
    }

    public static void show(final Activity activity, final String url, final OnChanged onChanged) {
        try {
            final BottomSheetDialog sheet = new BottomSheetDialog(activity);
            View view = activity.getLayoutInflater().inflate(R.layout.sheet_protection, null);
            sheet.setContentView(view);
            final String site = Cookies.siteOf(url);

            TextView siteView = view.findViewById(R.id.protect_site);
            siteView.setText(site == null ? activity.getString(R.string.browser_need_page) : site);

            final TextView status = view.findViewById(R.id.protect_status);
            final TextView siteState = view.findViewById(R.id.protect_site_state);
            final TextView updateState = view.findViewById(R.id.protect_update_state);
            final android.widget.ProgressBar spinner =
                    view.findViewById(R.id.protect_update_spinner);
            final android.widget.CompoundButton adsSwitch =
                    view.findViewById(R.id.protect_switch_ads);
            final android.widget.CompoundButton trackersSwitch =
                    view.findViewById(R.id.protect_switch_trackers);
            final android.widget.CompoundButton malwareSwitch =
                    view.findViewById(R.id.protect_switch_malware);
            final android.widget.CompoundButton siteSwitch =
                    view.findViewById(R.id.protect_switch_site);

            status.setText(statusLine(activity, site));
            adsSwitch.setChecked(Blocking.isOn(activity, Blocking.Kind.ADS));
            trackersSwitch.setChecked(Blocking.isOn(activity, Blocking.Kind.TRACKERS));
            malwareSwitch.setChecked(Blocking.isOn(activity, Blocking.Kind.MALWARE));

            bindSwitch(activity, adsSwitch, Blocking.Kind.ADS, onChanged);
            bindSwitch(activity, trackersSwitch, Blocking.Kind.TRACKERS, onChanged);
            bindSwitch(activity, malwareSwitch, Blocking.Kind.MALWARE, onChanged);

            siteSwitch.setEnabled(site != null);
            siteSwitch.setChecked(site != null && !Blocking.isOffFor(activity, url));
            if (site == null) {
                view.findViewById(R.id.protect_row_site).setVisibility(View.GONE);
            } else {
                siteState.setText(siteSwitch.isChecked()
                        ? R.string.protect_site_on : R.string.protect_site_off);
            }
            siteSwitch.setOnCheckedChangeListener(
                    new android.widget.CompoundButton.OnCheckedChangeListener() {
                        @Override
                        public void onCheckedChanged(android.widget.CompoundButton button,
                                                     boolean checked) {
                            if (site == null) return;
                            Blocking.setOffFor(activity, url, !checked);
                            siteState.setText(checked
                                    ? R.string.protect_site_on : R.string.protect_site_off);
                            if (onChanged != null) onChanged.onChanged();
                        }
                    });

            showListState(activity, updateState);
            view.findViewById(R.id.protect_row_update).setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            updateState.setText(R.string.protect_update_running);
                            spinner.setVisibility(View.VISIBLE);
                            new Thread(new Runnable() {
                                @Override
                                public void run() {
                                    final ListUpdater.Result result =
                                            ListUpdater.refresh(activity);
                                    activity.runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            spinner.setVisibility(View.GONE);
                                            if (result.ok) {
                                                updateState.setText(String.format(Locale.US,
                                                        activity.getString(
                                                                R.string.protect_update_ok),
                                                        totalEntries(activity)));
                                            } else {
                                                updateState.setText(activity.getString(
                                                        R.string.protect_update_failed,
                                                        result.error == null ? "" : result.error));
                                            }
                                            status.setText(statusLine(activity, Cookies.siteOf(url)));
                                            if (onChanged != null) onChanged.onChanged();
                                        }
                                    });
                                }
                            }, "list-update-now").start();
                        }
                    });

            sheet.show();
        } catch (Throwable tr) {
            Diag.log(activity, "protection sheet failed: " + tr.getClass().getSimpleName());
        }
    }

    private static void bindSwitch(final Activity activity, android.widget.CompoundButton view,
                                   final Blocking.Kind kind, final OnChanged onChanged) {
        view.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton button, boolean checked) {
                Blocking.setOn(activity, kind, checked);
                if (onChanged != null) onChanged.onChanged();
            }
        });
    }

    /** The line under the title: the day's counts, or one plain line when nothing was blocked. */
    private static String statusLine(Activity activity, String site) {
        if (site == null) return activity.getString(R.string.browser_need_page);
        int[] counts = Blocking.today(activity);
        if (counts[0] + counts[1] + counts[2] == 0) {
            return activity.getString(R.string.browser_blocked_none);
        }
        return String.format(Locale.US, activity.getString(R.string.browser_blocked_here),
                counts[0], counts[1], counts[2]);
    }

    private static int totalEntries(Activity activity) {
        return Blocking.entries(activity, Blocking.Kind.ADS)
                + Blocking.entries(activity, Blocking.Kind.TRACKERS)
                + Blocking.entries(activity, Blocking.Kind.MALWARE);
    }

    private static void showListState(Activity activity, TextView view) {
        long when = Blocking.lastUpdate(activity);
        if (when == 0L) {
            view.setText(String.format(Locale.US,
                    activity.getString(R.string.protect_update_never), totalEntries(activity)));
        } else {
            String date = new java.text.SimpleDateFormat("d MMM", new java.util.Locale("ar"))
                    .format(new java.util.Date(when));
            view.setText(String.format(Locale.US,
                    activity.getString(R.string.protect_update_at), date, totalEntries(activity)));
        }
    }
}
