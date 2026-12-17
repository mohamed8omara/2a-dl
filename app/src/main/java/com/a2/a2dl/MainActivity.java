package com.a2.a2dl;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.tabs.TabLayout;

import java.util.List;

/** Queue, downloads history and a small settings tab. */
public class MainActivity extends AppCompatActivity implements QueueBus.Listener {

    private static final int TAB_QUEUE = 0;
    private static final int TAB_HISTORY = 1;
    private static final int TAB_SETTINGS = 2;

    private TabLayout tabs;
    private RecyclerView list;
    private TextView empty;
    private ScrollView settingsPanel;
    private TextView tvEngine;
    private TextView tvAbout;
    private MaterialButton btnUpdate;

    private QueueDb db;
    private QueueAdapter queueAdapter;
    private HistoryAdapter historyAdapter;
    private int currentTab = TAB_QUEUE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Engine.start(this);
        db = new QueueDb(this);

        tabs = findViewById(R.id.tabs);
        list = findViewById(R.id.list);
        empty = findViewById(R.id.empty);
        settingsPanel = findViewById(R.id.settings_panel);
        tvEngine = findViewById(R.id.tv_engine_version);
        tvAbout = findViewById(R.id.tv_about);
        btnUpdate = findViewById(R.id.btn_update);

        list.setLayoutManager(new LinearLayoutManager(this));

        queueAdapter = new QueueAdapter(new QueueAdapter.Actions() {
            @Override
            public void onPause(QueueItem item) {
                sendAction(QueueService.ACTION_PAUSE, item.id);
            }

            @Override
            public void onResume(QueueItem item) {
                sendAction(QueueService.ACTION_RETRY, item.id);
            }

            @Override
            public void onCancel(QueueItem item) {
                sendAction(QueueService.ACTION_CANCEL, item.id);
            }
        });

        historyAdapter = new HistoryAdapter(new HistoryAdapter.Actions() {
            @Override
            public void onOpen(QueueItem item) {
                openItem(item);
            }

            @Override
            public void onRetry(QueueItem item) {
                sendAction(QueueService.ACTION_RETRY, item.id);
            }
        });

        tabs.addTab(tabs.newTab().setText(R.string.tab_queue));
        tabs.addTab(tabs.newTab().setText(R.string.tab_history));
        tabs.addTab(tabs.newTab().setText(R.string.tab_settings));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                currentTab = tab.getPosition();
                reload();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        findViewById(R.id.fab).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pasteAndOpen();
            }
        });

        btnUpdate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                updateEngine();
            }
        });

        findViewById(R.id.btn_clear_history).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                db.clearFinished();
                Store.clear(MainActivity.this);
                Toast.makeText(MainActivity.this, R.string.history_cleared, Toast.LENGTH_SHORT).show();
                reload();
            }
        });

        tvAbout.setText(getString(R.string.settings_about_value, BuildConfig.VERSION_NAME));

        requestNotificationPermission();
        bootstrapEngine();
    }

    @Override
    protected void onResume() {
        super.onResume();
        QueueBus.add(this);
        reload();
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
                reload();
            }
        });
    }

    private void sendAction(String action, long id) {
        Intent intent = new Intent(this, QueueService.class)
                .setAction(action)
                .putExtra(QueueService.EXTRA_ID, id);
        startService(intent);
        reload();
    }

    private void reload() {
        boolean settings = currentTab == TAB_SETTINGS;
        settingsPanel.setVisibility(settings ? View.VISIBLE : View.GONE);
        list.setVisibility(settings ? View.GONE : View.VISIBLE);

        if (settings) {
            empty.setVisibility(View.GONE);
            return;
        }

        List<QueueItem> items;
        if (currentTab == TAB_HISTORY) {
            list.setAdapter(historyAdapter);
            items = db.finished();
            historyAdapter.submit(items);
            empty.setText(R.string.history_empty);
        } else {
            list.setAdapter(queueAdapter);
            items = db.pending();
            queueAdapter.submit(items);
            empty.setText(R.string.queue_empty);
        }
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void pasteAndOpen() {
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip()) {
            Toast.makeText(this, R.string.clipboard_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            Toast.makeText(this, R.string.clipboard_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence text = clip.getItemAt(0).coerceToText(this);
        String url = FormatSheetActivity.firstUrl(text == null ? null : text.toString());
        if (url == null) {
            Toast.makeText(this, R.string.invalid_link, Toast.LENGTH_SHORT).show();
            return;
        }
        FormatSheetActivity.open(this, url);
    }

    private void openItem(QueueItem item) {
        if (item.fileUri == null || item.fileUri.isEmpty()) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(Uri.parse(item.fileUri), Media.mimeOf(item.title))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception ignored) {
            Toast.makeText(this, R.string.saved_to_downloads, Toast.LENGTH_SHORT).show();
        }
    }

    private void bootstrapEngine() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                Engine.awaitReady(240);
                String version = Engine.engineVersion(MainActivity.this);
                if (version == null && Engine.initError() == null) {
                    setEngineLabel(getString(R.string.updating_engine));
                    try {
                        Engine.update(MainActivity.this);
                    } catch (Throwable ignored) {
                        // Offline: the bundled engine still works.
                    }
                    version = Engine.engineVersion(MainActivity.this);
                }
                final String finalVersion = version;
                final String error = Engine.initError();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (finalVersion != null) {
                            tvEngine.setText(finalVersion);
                        } else if (error != null) {
                            tvEngine.setText(getString(R.string.engine_update_failed, error));
                        } else {
                            tvEngine.setText(R.string.engine_bundled);
                        }
                    }
                });
            }
        }, "a2dl-engine-bootstrap").start();
    }

    private void setEngineLabel(final String text) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                tvEngine.setText(text);
            }
        });
    }

    private void updateEngine() {
        btnUpdate.setEnabled(false);
        tvEngine.setText(R.string.updating_engine);
        new Thread(new Runnable() {
            @Override
            public void run() {
                String message;
                try {
                    boolean changed = Engine.update(MainActivity.this);
                    String version = Engine.engineVersion(MainActivity.this);
                    if (changed) {
                        message = getString(R.string.engine_updated) + (version == null ? "" : " · " + version);
                    } else {
                        message = getString(R.string.engine_up_to_date) + (version == null ? "" : " · " + version);
                    }
                } catch (Throwable tr) {
                    message = getString(R.string.engine_update_failed, String.valueOf(tr.getMessage()));
                }
                final String result = message;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        btnUpdate.setEnabled(true);
                        tvEngine.setText(result);
                        Toast.makeText(MainActivity.this, result, Toast.LENGTH_LONG).show();
                    }
                });
            }
        }, "a2dl-engine-update").start();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 42);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }
}
