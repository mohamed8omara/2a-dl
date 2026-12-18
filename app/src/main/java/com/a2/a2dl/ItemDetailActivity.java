package com.a2.a2dl;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.view.View;
import android.widget.DatePicker;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Everything about one download: state, numbers, source and the actions on it. */
public class ItemDetailActivity extends AppCompatActivity implements QueueBus.Listener {

    public static final String EXTRA_ID = "id";

    private long id = -1;
    private QueueDb db;
    private TextView title;
    private TextView status;
    private TextView detail;
    private TextView source;
    private TextView mediaUrl;
    private MaterialButton mediaCopy;
    private MaterialButton mediaShare;
    private TextView error;
    private TextView location;
    private TextView created;
    private LinearProgressIndicator progress;
    private MaterialButton primary;
    private MaterialButton secondary;
    private MaterialButton open;
    private MaterialButton play;
    private MaterialButton login;
    private MaterialButton schedule;

    public static void open(android.content.Context context, long id) {
        Intent intent = new Intent(context, ItemDetailActivity.class);
        intent.putExtra(EXTRA_ID, id);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_detail);
            db = new QueueDb(this);
            id = getIntent().getLongExtra(EXTRA_ID, -1);

            title = findViewById(R.id.detail_title);
            status = findViewById(R.id.detail_status);
            detail = findViewById(R.id.detail_numbers);
            source = findViewById(R.id.detail_source);
            mediaUrl = findViewById(R.id.detail_media_url);
            mediaCopy = findViewById(R.id.btn_media_copy);
            mediaShare = findViewById(R.id.btn_media_share);
            play = findViewById(R.id.detail_play);
            error = findViewById(R.id.detail_error);
            location = findViewById(R.id.detail_location);
            created = findViewById(R.id.detail_created);
            progress = findViewById(R.id.detail_progress);
            primary = findViewById(R.id.detail_primary);
            secondary = findViewById(R.id.detail_secondary);
            open = findViewById(R.id.detail_open);
            login = findViewById(R.id.detail_login);
            schedule = findViewById(R.id.detail_schedule);

            findViewById(R.id.detail_back).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });

            location.setText(getString(R.string.settings_folder_value));
            render();
        } catch (Throwable tr) {
            CrashLog.write(this, "item detail", tr);
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        QueueBus.add(this);
        render();
    }

    @Override
    protected void onPause() {
        QueueBus.remove(this);
        super.onPause();
    }

    @Override
    public void onQueueChanged() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                render();
            }
        });
    }

    private void render() {
        QueueItem item = db.get(id);
        if (item == null) {
            finish();
            return;
        }

        String shownTitle = item.title == null ? "" : item.title.trim();
        if (shownTitle.isEmpty()) {
            String host = Cookies.hostOf(item.url);
            shownTitle = host == null ? item.url : host;
        }
        title.setText(shownTitle);
        status.setText(statusText(item.status));
        detail.setText(numbers(item));
        source.setText(item.url);
        error.setVisibility(item.error == null || item.error.isEmpty() ? View.GONE : View.VISIBLE);
        error.setText(item.error == null ? "" : item.error);

        long when = item.finishedAt > 0 ? item.finishedAt : item.createdAt;
        created.setText(when > 0
                ? new SimpleDateFormat("d MMM yyyy · HH:mm", new Locale("ar")).format(new Date(when))
                : "");

        if (item.progress >= 0 && !item.isFinished()) {
            progress.setVisibility(View.VISIBLE);
            progress.setIndeterminate(false);
            progress.setProgressCompat(item.progress, true);
        } else if (QueueItem.STATUS_ACTIVE.equals(item.status)) {
            progress.setVisibility(View.VISIBLE);
            progress.setIndeterminate(true);
        } else {
            progress.setVisibility(View.GONE);
        }

        boolean active = QueueItem.STATUS_ACTIVE.equals(item.status);
        boolean paused = QueueItem.STATUS_PAUSED.equals(item.status)
                || QueueItem.STATUS_INTERRUPTED.equals(item.status);
        boolean failed = QueueItem.STATUS_ERROR.equals(item.status);

        if (active) {
            primary.setText(R.string.action_pause);
            primary.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    send(QueueService.ACTION_PAUSE);
                }
            });
        } else if (paused || failed || QueueItem.STATUS_QUEUED.equals(item.status)) {
            primary.setText(paused ? R.string.action_resume : R.string.action_retry);
            primary.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    send(QueueService.ACTION_RETRY);
                }
            });
        } else {
            primary.setVisibility(View.GONE);
        }

        boolean canCancel = !item.isFinished();
        secondary.setVisibility(canCancel ? View.VISIBLE : View.GONE);
        secondary.setText(R.string.action_cancel);
        secondary.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                send(QueueService.ACTION_CANCEL);
            }
        });

        renderMedia(item);
        renderSchedule(item);

        final String failedUrl = item.url;
        boolean needsLogin = failed && ErrorTranslator.needsLogin(item.error);
        login.setVisibility(needsLogin ? View.VISIBLE : View.GONE);
        login.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(ItemDetailActivity.this, LoginWebViewActivity.class)
                        .putExtra(LoginWebViewActivity.EXTRA_URL, failedUrl));
            }
        });

        if (play != null) {
            boolean playable = Play.canPlay(item);
            play.setVisibility(playable ? View.VISIBLE : View.GONE);
            play.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    QueueItem current = db.get(id);
                    if (current != null) Play.open(ItemDetailActivity.this, current);
                }
            });
        }

        final boolean hasFile = item.fileUri != null && !item.fileUri.isEmpty();
        open.setVisibility(hasFile ? View.VISIBLE : View.GONE);
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                QueueItem current = db.get(id);
                if (current == null || current.fileUri.isEmpty()) return;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW)
                            .setDataAndType(Uri.parse(current.fileUri), Media.mimeOf(current.title))
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                } catch (Throwable tr) {
                    Toast.makeText(ItemDetailActivity.this, R.string.saved_to_downloads,
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void renderMedia(final QueueItem item) {
        if (mediaUrl == null) return;
        final String direct = item.mediaUrl == null ? "" : item.mediaUrl.trim();
        boolean ready = !direct.isEmpty();
        mediaUrl.setText(ready ? direct : getString(R.string.detail_media_pending));
        mediaCopy.setVisibility(ready ? View.VISIBLE : View.GONE);
        mediaShare.setVisibility(ready ? View.VISIBLE : View.GONE);
        mediaCopy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                android.content.ClipboardManager manager =
                        (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (manager == null) return;
                manager.setPrimaryClip(android.content.ClipData.newPlainText("2A DL media", direct));
                Toast.makeText(ItemDetailActivity.this, R.string.detail_media_copied,
                        Toast.LENGTH_SHORT).show();
            }
        });
        mediaShare.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, direct));
                } catch (Throwable tr) {
                    Toast.makeText(ItemDetailActivity.this, R.string.detail_media_copied,
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void renderSchedule(final QueueItem item) {
        if (schedule == null) return;
        if (item.isFinished()) {
            schedule.setVisibility(View.GONE);
            return;
        }
        schedule.setVisibility(View.VISIBLE);
        boolean waiting = item.isWaitingForSchedule();
        schedule.setText(waiting ? R.string.detail_unschedule : R.string.detail_schedule);
        schedule.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (item.isWaitingForSchedule()) {
                    db.setScheduledAt(id, 0L);
                    Scheduler.ensure(ItemDetailActivity.this);
                    Toast.makeText(ItemDetailActivity.this, R.string.scheduled_cleared,
                            Toast.LENGTH_SHORT).show();
                    render();
                } else {
                    pickDate();
                }
            }
        });
    }

    private void pickDate() {
        final java.util.Calendar now = java.util.Calendar.getInstance();
        DatePickerDialog dialog = new DatePickerDialog(this, new DatePickerDialog.OnDateSetListener() {
            @Override
            public void onDateSet(DatePicker view, int year, int month, int day) {
                pickTime(year, month, day);
            }
        }, now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH),
                now.get(java.util.Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMinDate(now.getTimeInMillis());
        dialog.show();
    }

    private void pickTime(final int year, final int month, final int day) {
        java.util.Calendar now = java.util.Calendar.getInstance();
        TimePickerDialog dialog = new TimePickerDialog(this, new TimePickerDialog.OnTimeSetListener() {
            @Override
            public void onTimeSet(TimePicker view, int hour, int minute) {
                java.util.Calendar when = java.util.Calendar.getInstance();
                when.set(java.util.Calendar.YEAR, year);
                when.set(java.util.Calendar.MONTH, month);
                when.set(java.util.Calendar.DAY_OF_MONTH, day);
                when.set(java.util.Calendar.HOUR_OF_DAY, hour);
                when.set(java.util.Calendar.MINUTE, minute);
                when.set(java.util.Calendar.SECOND, 0);
                long target = when.getTimeInMillis();
                if (target <= System.currentTimeMillis() + 30000L) {
                    // A time that already passed means the same clock time tomorrow.
                    target += 24L * 60 * 60 * 1000;
                }
                db.setScheduledAt(id, target);
                db.setStatus(id, QueueItem.STATUS_QUEUED);
                Scheduler.ensure(ItemDetailActivity.this);
                Diag.log(ItemDetailActivity.this, "scheduled #" + id + " at " + target);
                Toast.makeText(ItemDetailActivity.this, R.string.scheduled_done,
                        Toast.LENGTH_LONG).show();
                render();
            }
        }, now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE), true);
        dialog.show();
    }

    private String numbers(QueueItem item) {
        StringBuilder sb = new StringBuilder();
        if (item.label != null && !item.label.isEmpty()) sb.append(item.label);
        if (item.progress >= 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(item.progress).append("%");
            String downloaded = item.downloadedText();
            if (!downloaded.isEmpty()) sb.append(" · ").append(downloaded);
            if (!item.totalText.isEmpty()) sb.append(" من ").append(item.totalText);
        }
        if (!item.speedText.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(item.speedText);
        }
        if (!item.etaText.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("باقي ").append(item.etaText);
        }
        if (item.isWaitingForSchedule()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(getString(R.string.scheduled_for,
                    new SimpleDateFormat("d MMM yyyy · HH:mm", new Locale("ar"))
                            .format(new Date(item.scheduledAt))));
        }
        if (!item.fragText.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("أجزاء ").append(item.fragText);
        }
        return sb.toString();
    }

    private String statusText(String value) {
        if (QueueItem.STATUS_ACTIVE.equals(value)) return getString(R.string.status_active);
        if (QueueItem.STATUS_PAUSED.equals(value)) return getString(R.string.status_paused);
        if (QueueItem.STATUS_INTERRUPTED.equals(value)) return getString(R.string.status_interrupted);
        if (QueueItem.STATUS_DONE.equals(value)) return getString(R.string.status_done);
        if (QueueItem.STATUS_ERROR.equals(value)) return getString(R.string.status_error);
        if (QueueItem.STATUS_CANCELED.equals(value)) return getString(R.string.status_canceled);
        return getString(R.string.status_queued);
    }

    private void send(String action) {
        Intent intent = new Intent(this, QueueService.class)
                .setAction(action)
                .putExtra(QueueService.EXTRA_ID, id);
        startService(intent);
        render();
    }
}
