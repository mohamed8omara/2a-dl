package com.a2.a2dl;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;

/**
 * The contextual bar shown while rows are selected: how many, select all, the bulk actions, and
 * an X to leave selection mode. Two instances exist (التنزيلات and الطوابير); each drives the same
 * selection held by the activity.
 */
public class SelectionBar extends LinearLayout {

    public interface Listener {
        void onClose();

        void onSelectAll();

        void onPause();

        void onRetry();

        void onShare();

        void onDelete();

        void onOpen();

        void onPlay();

        void onMove();
    }

    private TextView count;
    private MaterialButton all;
    private MaterialButton pause;
    private MaterialButton retry;
    private MaterialButton share;
    private MaterialButton delete;
    private MaterialButton open;
    private MaterialButton play;
    private MaterialButton move;
    private Listener listener;

    public SelectionBar(Context context, AttributeSet attrs) {
        super(context, attrs);
        inflate(context, R.layout.view_selection_bar, this);
        setVisibility(GONE);
        count = findViewById(R.id.sel_count);
        all = findViewById(R.id.sel_all);
        pause = findViewById(R.id.sel_pause);
        retry = findViewById(R.id.sel_retry);
        share = findViewById(R.id.sel_share);
        delete = findViewById(R.id.sel_delete);
        open = findViewById(R.id.sel_open);
        play = findViewById(R.id.sel_play);
        move = findViewById(R.id.sel_move);
        move.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onMove();
            }
        });
        open.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onOpen();
            }
        });
        play.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onPlay();
            }
        });
        findViewById(R.id.sel_close).setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onClose();
            }
        });
        all.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onSelectAll();
            }
        });
        pause.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onPause();
            }
        });
        retry.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onRetry();
            }
        });
        share.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onShare();
            }
        });
        delete.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onDelete();
            }
        });
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Called by the activity whenever the selection or the visible rows change. */
    public void update(boolean active, int selectedCount, int visibleCount,
                       boolean canPause, boolean canRetry, boolean canShare, boolean canDelete,
                       boolean canOpen, boolean canPlay) {
        setVisibility(active ? VISIBLE : GONE);
        if (!active) return;
        count.setText(getContext().getString(R.string.sel_count, selectedCount));
        all.setVisibility(selectedCount < visibleCount ? VISIBLE : GONE);
        pause.setVisibility(canPause ? VISIBLE : GONE);
        retry.setVisibility(canRetry ? VISIBLE : GONE);
        share.setVisibility(canShare ? VISIBLE : GONE);
        delete.setVisibility(canDelete ? VISIBLE : GONE);
        open.setVisibility(canOpen ? VISIBLE : GONE);
        play.setVisibility(canPlay ? VISIBLE : GONE);
        move.setVisibility(canDelete ? VISIBLE : GONE);
    }
}
