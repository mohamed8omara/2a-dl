package com.a2.a2dl;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;

/**
 * One card per download. The same adapter draws the التنزيلات list (every item, filtered) and the
 * الطوابير list (running, waiting and scheduled groups, with a small heading row between them).
 */
public class QueueAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface Actions {
        void onPause(QueueItem item);

        void onResume(QueueItem item);

        void onCancel(QueueItem item);

        void onOpen(QueueItem item);

        void onOpenDetail(QueueItem item);

        void onLongPress(QueueItem item);

        void onToggle(QueueItem item);

        void onPlay(QueueItem item);
    }

    private static final int TYPE_ITEM = 0;
    private static final int TYPE_HEADER = 1;

    private final List<Object> rows = new ArrayList<>();
    private final Actions actions;
    private boolean selecting;
    private java.util.Set<Long> selected = java.util.Collections.emptySet();

    public QueueAdapter(Actions actions) {
        this.actions = actions;
    }

    public void submit(List<QueueItem> next) {
        rows.clear();
        if (next != null) rows.addAll(next);
        notifyDataSetChanged();
    }

    /** Selection mode: rows show a check and a tap toggles instead of opening the detail screen. */
    public void setSelection(boolean active, java.util.Set<Long> ids) {
        this.selecting = active;
        this.selected = ids == null ? java.util.Collections.emptySet() : ids;
        notifyDataSetChanged();
    }

    /** Rows may be a QueueItem or a String used as a group heading. */
    public void submitGrouped(List<Object> next) {
        rows.clear();
        if (next != null) rows.addAll(next);
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position) instanceof String ? TYPE_HEADER : TYPE_ITEM;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            return new HeaderVH(inflater.inflate(R.layout.item_section, parent, false));
        }
        return new VH(inflater.inflate(R.layout.item_queue, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object row = rows.get(position);
        if (holder instanceof HeaderVH) {
            ((HeaderVH) holder).bind(String.valueOf(row));
        } else {
            ((VH) holder).bind((QueueItem) row, actions, selecting, selected);
        }
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class HeaderVH extends RecyclerView.ViewHolder {
        private final TextView title;

        HeaderVH(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.tv_section);
        }

        void bind(String text) {
            title.setText(text);
        }
    }

    static class VH extends RecyclerView.ViewHolder {
        private final TextView title;
        private final TextView status;
        private final TextView meta;
        private final TextView detail;
        private final TextView location;
        private final LinearProgressIndicator progress;
        private final MaterialButton primary;
        private final MaterialButton secondary;
        private final android.widget.ImageView check;

        VH(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.tv_title);
            status = itemView.findViewById(R.id.tv_status);
            meta = itemView.findViewById(R.id.tv_meta);
            detail = itemView.findViewById(R.id.tv_detail);
            location = itemView.findViewById(R.id.tv_location);
            progress = itemView.findViewById(R.id.progress);
            primary = itemView.findViewById(R.id.btn_primary);
            secondary = itemView.findViewById(R.id.btn_secondary);
            check = itemView.findViewById(R.id.check);
        }

        void bind(final QueueItem item, final Actions actions, final boolean selecting,
                  final java.util.Set<Long> selected) {
            String shownTitle = item.title == null ? "" : item.title.trim();
            if (shownTitle.isEmpty()) {
                String host = Cookies.hostOf(item.url);
                shownTitle = host == null ? item.url : host;
            }
            title.setText(shownTitle);

            int statusRes = item.isWaitingForSchedule()
                    ? R.string.queues_scheduled : statusLabel(item.status);
            status.setText(statusRes);
            status.setTextColor(statusColor(itemView, item.status));

            StringBuilder info = new StringBuilder(item.label == null ? "" : item.label);
            if (item.isWaitingForSchedule()) {
                if (info.length() > 0) info.append(" · ");
                info.append(itemView.getContext().getString(R.string.scheduled_badge, when(item.scheduledAt)));
            }
            meta.setText(info.toString());
            meta.setVisibility(info.length() == 0 ? View.GONE : View.VISIBLE);

            if (QueueItem.STATUS_ACTIVE.equals(item.status)) {
                progress.setVisibility(View.VISIBLE);
                if (item.progress < 0) {
                    progress.setIndeterminate(true);
                } else {
                    progress.setIndeterminate(false);
                    progress.setProgressCompat(item.progress, true);
                }
            } else if (QueueItem.STATUS_PAUSED.equals(item.status)
                    || QueueItem.STATUS_INTERRUPTED.equals(item.status)) {
                progress.setVisibility(View.VISIBLE);
                progress.setIndeterminate(false);
                progress.setProgressCompat(Math.max(item.progress, 0), false);
            } else {
                progress.setVisibility(View.GONE);
            }

            String detailText = detailLine(item);
            detail.setText(detailText);
            detail.setVisibility(detailText.isEmpty() ? View.GONE : View.VISIBLE);
            location.setText(itemView.getContext().getString(R.string.settings_folder_value));

            final boolean isSelected = selecting && selected.contains(item.id);
            if (check != null) {
                check.setVisibility(selecting ? View.VISIBLE : View.GONE);
                check.setImageResource(isSelected ? R.drawable.ic_check_on : R.drawable.ic_check_off);
            }
            if (itemView instanceof com.google.android.material.card.MaterialCardView) {
                com.google.android.material.card.MaterialCardView card =
                        (com.google.android.material.card.MaterialCardView) itemView;
                card.setStrokeWidth(isSelected ? dp(2) : dp(1));
                card.setStrokeColor(itemView.getContext().getColor(
                        isSelected ? R.color.brand : R.color.hairline));
                card.setCardBackgroundColor(itemView.getContext().getColor(
                        isSelected ? R.color.brand_container : R.color.surface));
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

            if (selecting) {
                primary.setVisibility(View.GONE);
                secondary.setVisibility(View.GONE);
                return;
            }
            boolean finished = item.isFinished();
            boolean paused = QueueItem.STATUS_PAUSED.equals(item.status)
                    || QueueItem.STATUS_INTERRUPTED.equals(item.status);
            if (finished) {
                primary.setVisibility(View.VISIBLE);
                primary.setText(QueueItem.STATUS_DONE.equals(item.status)
                        ? R.string.action_open : R.string.action_retry);
                primary.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (QueueItem.STATUS_DONE.equals(item.status)) actions.onOpen(item);
                        else actions.onResume(item);
                    }
                });
                if (Play.canPlay(item)) {
                    secondary.setVisibility(View.VISIBLE);
                    secondary.setText(R.string.action_play);
                    secondary.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            actions.onPlay(item);
                        }
                    });
                } else {
                    secondary.setVisibility(View.GONE);
                }
            } else if (QueueItem.STATUS_QUEUED.equals(item.status)
                    || QueueItem.STATUS_WAITING_NETWORK.equals(item.status)) {
                primary.setVisibility(View.GONE);
                secondary.setVisibility(View.VISIBLE);
                secondary.setText(R.string.action_cancel);
                secondary.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        actions.onCancel(item);
                    }
                });
            } else {
                primary.setVisibility(View.VISIBLE);
                primary.setText(paused ? R.string.action_resume : R.string.action_pause);
                primary.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (QueueItem.STATUS_PAUSED.equals(item.status)
                                || QueueItem.STATUS_INTERRUPTED.equals(item.status)) {
                            actions.onResume(item);
                        } else {
                            actions.onPause(item);
                        }
                    }
                });
                secondary.setVisibility(View.VISIBLE);
                secondary.setText(R.string.action_cancel);
                secondary.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        actions.onCancel(item);
                    }
                });
            }
        }

        private int dp(int value) {
            return Math.round(value * itemView.getResources().getDisplayMetrics().density);
        }

        private int statusColor(View view, String value) {
            int color = R.color.brand;
            if (QueueItem.STATUS_DONE.equals(value)) color = R.color.ok;
            else if (QueueItem.STATUS_ERROR.equals(value) || QueueItem.STATUS_CANCELED.equals(value)) {
                color = R.color.danger;
            } else if (QueueItem.STATUS_PAUSED.equals(value)
                    || QueueItem.STATUS_INTERRUPTED.equals(value)) {
                color = R.color.warn;
            } else if (QueueItem.STATUS_QUEUED.equals(value)) {
                color = R.color.text_muted;
            } else if (QueueItem.STATUS_WAITING_NETWORK.equals(value)) {
                color = R.color.warn;
            }
            return view.getContext().getColor(color);
        }

        private String when(long ts) {
            return new java.text.SimpleDateFormat("d MMM · HH:mm", new java.util.Locale("ar"))
                    .format(new java.util.Date(ts));
        }

        private String detailLine(QueueItem item) {
            StringBuilder sb = new StringBuilder();
            if (QueueItem.STATUS_ACTIVE.equals(item.status)) {
                if (item.progress >= 0) sb.append(item.progress).append("%");
                if (!item.downloadedText().isEmpty() || !item.totalText.isEmpty()) {
                    if (sb.length() > 0) sb.append(" · ");
                    if (!item.downloadedText().isEmpty()) sb.append(item.downloadedText());
                    if (!item.totalText.isEmpty()) {
                        if (!item.downloadedText().isEmpty()) sb.append(" من ");
                        sb.append(item.totalText);
                    }
                }
                if (!item.speedText.isEmpty()) {
                    if (sb.length() > 0) sb.append(" · ");
                    sb.append(item.speedText);
                }
                if (!item.etaText.isEmpty()) {
                    if (sb.length() > 0) sb.append(" · ");
                    sb.append("باقي ").append(item.etaText);
                }
                if (!item.fragText.isEmpty()) {
                    if (sb.length() > 0) sb.append(" · ");
                    sb.append("أجزاء ").append(item.fragText);
                }
                if (sb.length() == 0) sb.append(itemView.getContext().getString(R.string.preparing));
            } else if (QueueItem.STATUS_DONE.equals(item.status)) {
                if (!item.totalText.isEmpty()) sb.append(item.totalText);
            } else if (QueueItem.STATUS_ERROR.equals(item.status)) {
                ErrorTranslator.Message message = ErrorTranslator.translate(item.error);
                if (message != null && message.title != null) sb.append(message.title);
            } else if ((QueueItem.STATUS_PAUSED.equals(item.status)
                    || QueueItem.STATUS_INTERRUPTED.equals(item.status)) && item.progress >= 0) {
                sb.append(item.progress).append("%");
            }
            return sb.toString();
        }

        private int statusLabel(String status) {
            if (QueueItem.STATUS_ACTIVE.equals(status)) return R.string.status_active;
            if (QueueItem.STATUS_PAUSED.equals(status)) return R.string.status_paused;
            if (QueueItem.STATUS_INTERRUPTED.equals(status)) return R.string.status_interrupted;
            if (QueueItem.STATUS_DONE.equals(status)) return R.string.status_done;
            if (QueueItem.STATUS_ERROR.equals(status)) return R.string.status_error;
            if (QueueItem.STATUS_CANCELED.equals(status)) return R.string.status_canceled;
            if (QueueItem.STATUS_WAITING_NETWORK.equals(status)) return R.string.status_waiting_network;
            return R.string.status_queued;
        }
    }
}
