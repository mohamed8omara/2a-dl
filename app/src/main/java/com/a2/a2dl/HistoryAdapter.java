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
    }

    private final List<QueueItem> items = new ArrayList<>();
    private final Actions actions;

    public HistoryAdapter(Actions actions) {
        this.actions = actions;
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
        holder.bind(items.get(position), actions);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        private final TextView title;
        private final TextView meta;
        private final View retry;
        private final SimpleDateFormat format = new SimpleDateFormat("d MMM · HH:mm", new Locale("ar"));

        VH(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.tv_title);
            meta = itemView.findViewById(R.id.tv_meta);
            retry = itemView.findViewById(R.id.btn_retry);
        }

        void bind(final QueueItem item, final Actions actions) {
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

            if (retry != null) {
                retry.setVisibility(QueueItem.STATUS_ERROR.equals(item.status) ? View.VISIBLE : View.GONE);
                retry.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        actions.onRetry(item);
                    }
                });
            }

            itemView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (QueueItem.STATUS_DONE.equals(item.status)) actions.onOpen(item);
                    else if (QueueItem.STATUS_ERROR.equals(item.status)) actions.onRetry(item);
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
