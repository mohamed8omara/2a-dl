package com.mohamed8omara.a2dl;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private TextView tvEngine;
    private TextView tvEmpty;
    private LinearLayout listContainer;
    private Button btnUpdate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvEngine = findViewById(R.id.tv_engine_version);
        tvEmpty = findViewById(R.id.tv_empty);
        listContainer = findViewById(R.id.list_container);
        btnUpdate = findViewById(R.id.btn_update);

        findViewById(R.id.btn_paste).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pasteAndDownload();
            }
        });

        btnUpdate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                updateEngine();
            }
        });

        requestNotificationPermission();
        bootstrapEngine();
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderHistory();
    }

    private void pasteAndDownload() {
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
        String url = ShareSheetActivity.firstUrl(text == null ? null : text.toString());
        if (url == null) {
            Toast.makeText(this, R.string.invalid_link, Toast.LENGTH_SHORT).show();
            return;
        }
        ShareSheetActivity.open(this, url);
    }

    /**
     * Waits for the engine, then pulls the current yt-dlp from GitHub the first time the app
     * runs, because the binary bundled with the library ages quickly.
     */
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
                        // Offline or rate limited: the bundled engine still works.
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

    private void renderHistory() {
        List<Store.Item> items = Store.list(this);
        listContainer.removeAllViews();
        if (items.isEmpty()) {
            tvEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvEmpty.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        SimpleDateFormat format = new SimpleDateFormat("d MMM · HH:mm", new Locale("ar"));
        for (final Store.Item item : items) {
            View row = inflater.inflate(R.layout.item_history, listContainer, false);
            TextView title = row.findViewById(R.id.tv_item_title);
            TextView meta = row.findViewById(R.id.tv_item_meta);
            title.setText(item.title);

            StringBuilder info = new StringBuilder();
            if (item.quality != null && !item.quality.isEmpty()) info.append(item.quality);
            if (item.ts > 0) {
                if (info.length() > 0) info.append(" · ");
                info.append(format.format(new Date(item.ts)));
            }
            meta.setText(info.toString());

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openItem(item);
                }
            });
            listContainer.addView(row);
        }
    }

    private void openItem(Store.Item item) {
        if (item.uri == null || item.uri.isEmpty()) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(Uri.parse(item.uri), Media.mimeOf(item.title))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception ignored) {
            Toast.makeText(this, R.string.saved_to_downloads, Toast.LENGTH_SHORT).show();
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 42);
    }
}
