package com.a2.a2dl;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Finished queue rows: saved, failed or cancelled downloads. */
public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.VH> {

    public interface Actions {
        void onOpen(QueueItem item);

        void onRetry(QueueItem item);

        void onOpenDetail(QueueItem item);

        void onLongPress(QueueItem item);

        void onToggle(QueueItem item);

        void onPlay(QueueItem item);
    }

    private final List<QueueItem> items = new ArrayList<>();
    private final Actions actions;
    private boolean selecting;
    private java.util.Set<Long> selected = java.util.Collections.emptySet();

    public HistoryAdapter(Actions actions) {
        this.actions = actions;
    }

    /** Selection mode: rows show a check and a tap toggles instead of opening the detail screen. */
    public void setSelection(boolean active, java.util.Set<Long> ids) {
        this.selecting = active;
        this.selected = ids == null ? java.util.Collections.emptySet() : ids;
        notifyDataSetChanged();
    }

    public void submit(List<QueueItem> next) {
        items.clear();
        if (next != null) items.addAll(next);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_history, parent, false);
        return new VH(view);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        holder.bind(items.get(position), actions, selecting, selected);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        private final TextView title;
        private final TextView meta;
        private final View retry;
        private final android.widget.ImageView check;
        private final SimpleDateFormat format = new SimpleDateFormat("d MMM · HH:mm", new Locale("ar"));

        VH(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.tv_title);
            meta = itemView.findViewById(R.id.tv_meta);
            retry = itemView.findViewById(R.id.btn_retry);
            check = itemView.findViewById(R.id.check);
        }

        void bind(final QueueItem item, final Actions actions, final boolean selecting,
                  final java.util.Set<Long> selected) {
            title.setText(item.title == null || item.title.isEmpty() ? item.url : item.title);

            StringBuilder info = new StringBuilder(item.label == null ? "" : item.label);
            if (item.status != null && !item.status.isEmpty()) {
                if (info.length() > 0) info.append(" · ");
                info.append(itemView.getContext().getString(statusLabel(item.status)));
            }
            long when = item.finishedAt > 0 ? item.finishedAt : item.createdAt;
            if (when > 0) {
                if (info.length() > 0) info.append(" · ");
                info.append(format.format(new Date(when)));
            }
            if (QueueItem.STATUS_ERROR.equals(item.status) && item.error != null && !item.error.isEmpty()) {
                info.append("\n").append(item.error);
            }
            meta.setText(info.toString());

            final boolean isSelected = selecting && selected.contains(item.id);
            if (check != null) {
                check.setVisibility(selecting ? View.VISIBLE : View.GONE);
                check.setImageResource(isSelected ? R.drawable.ic_check_on : R.drawable.ic_check_off);
            }
            if (itemView instanceof com.google.android.material.card.MaterialCardView) {
                com.google.android.material.card.MaterialCardView card =
                        (com.google.android.material.card.MaterialCardView) itemView;
                card.setStrokeWidth(isSelected ? Math.round(2 * itemView.getResources()
                        .getDisplayMetrics().density) : Math.round(itemView.getResources()
                        .getDisplayMetrics().density));
                card.setStrokeColor(itemView.getContext().getColor(
                        isSelected ? R.color.brand : R.color.hairline));
                card.setCardBackgroundColor(itemView.getContext().getColor(
                        isSelected ? R.color.brand_container : R.color.surface));
            }

            if (retry != null) {
                boolean failed = QueueItem.STATUS_ERROR.equals(item.status);
                boolean playable = Play.canPlay(item);
                boolean show = !selecting && (failed || playable);
                retry.setVisibility(show ? View.VISIBLE : View.GONE);
                if (retry instanceof android.widget.TextView) {
                    ((android.widget.TextView) retry).setText(
                            failed ? R.string.action_retry : R.string.action_play);
                }
                retry.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (failed) actions.onRetry(item);
                        else actions.onPlay(item);
                    }
                });
            }

            itemView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (selecting) actions.onToggle(item);
                    else actions.onOpenDetail(item);
                }
            });
            itemView.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    actions.onLongPress(item);
                    return true;
                }
            });
        }

        private int statusLabel(String status) {
            if (QueueItem.STATUS_DONE.equals(status)) return R.string.status_done;
            if (QueueItem.STATUS_ERROR.equals(status)) return R.string.status_error;
            if (QueueItem.STATUS_CANCELED.equals(status)) return R.string.status_canceled;
            return R.string.status_queued;
        }
    }
}
