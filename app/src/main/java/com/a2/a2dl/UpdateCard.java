package com.a2.a2dl;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/**
 * The update card: a rounded card over a dimmed screen with the app's icon, the new version,
 * the ring and one status line. It appears the moment the download starts and stays until the
 * installer opens, or until it is dismissed after a failure.
 */
final class UpdateCard {

    private final Activity activity;
    private final View overlay;
    private final RingView ring;
    private final TextView status;
    private final TextView version;

    private UpdateCard(Activity activity) {
        this.activity = activity;
        overlay = LayoutInflater.from(activity).inflate(R.layout.view_update_card, null, false);
        ring = overlay.findViewById(R.id.update_ring);
        status = overlay.findViewById(R.id.update_status);
        version = overlay.findViewById(R.id.update_version);
        TextView title = overlay.findViewById(R.id.update_title);
        title.setText(Update.t("تحديث 2A DL", "2A DL update"));
    }

    static UpdateCard show(Activity activity, String versionText) {
        UpdateCard card = new UpdateCard(activity);
        card.version.setText(Update.t("الإصدار ", "version ") + versionText);
        card.ring.setPercent(0);
        card.status.setText(Update.t("بيتنزّل التحديث…", "Downloading the update…"));
        ViewGroup root = activity.findViewById(android.R.id.content);
        root.addView(card.overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return card;
    }

    void setProgress(int percent) {
        ring.setPercent(percent);
    }

    void setReady() {
        ring.setPercent(100);
        status.setText(Update.t("خلص التحميل، جاهز للتثبيت", "Downloaded, ready to install"));
        status.setTextColor(activity.getColor(R.color.brand));
        status.setTypeface(Typeface.DEFAULT_BOLD);
    }

    void setFailed() {
        ring.setPercent(0);
        status.setText(Update.t("التنزيل ما كملش", "The download did not finish"));
        status.setTextColor(activity.getColor(R.color.danger));
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                hide();
            }
        });
    }

    boolean isShowing() {
        return overlay.getParent() != null;
    }

    void hide() {
        ViewGroup root = activity.findViewById(android.R.id.content);
        root.removeView(overlay);
    }
}
