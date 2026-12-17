package com.a2.a2dl;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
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
    private TextView error;
    private TextView location;
    private TextView created;
    private LinearProgressIndicator progress;
    private MaterialButton primary;
    private MaterialButton secondary;
    private MaterialButton open;
    private MaterialButton login;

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
            error = findViewById(R.id.detail_error);
            location = findViewById(R.id.detail_location);
            created = findViewById(R.id.detail_created);
            progress = findViewById(R.id.detail_progress);
            primary = findViewById(R.id.detail_primary);
            secondary = findViewById(R.id.detail_secondary);
            open = findViewById(R.id.detail_open);
            login = findViewById(R.id.detail_login);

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

        title.setText(item.title == null || item.title.isEmpty() ? item.url : item.title);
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
