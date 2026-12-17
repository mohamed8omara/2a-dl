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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.tabs.TabLayout;

import java.util.List;

/** Queue, downloads history and a small settings tab. */
public class MainActivity extends AppCompatActivity implements QueueBus.Listener {

    private static final int TAB_QUEUE = 0;
    private static final int TAB_HISTORY = 1;
    private static final int TAB_SETTINGS = 2;
    private static final int REQ_COOKIES = 51;

    private TabLayout tabs;
    private RecyclerView list;
    private TextView empty;
    private ScrollView settingsPanel;
    private TextView tvEngine;
    private TextView tvAbout;
    private MaterialButton btnUpdate;
    private View clipboardCard;
    private View urlCard;
    private EditText urlInput;
    private TextView clipboardUrl;
    private TextView tvDiag;
    private TextView tvCookies;
    private TextView tvCookieSites;
    private String pendingClipUrl = "";

    private QueueDb db;
    private QueueAdapter queueAdapter;
    private HistoryAdapter historyAdapter;
    private int currentTab = TAB_QUEUE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_main);
        } catch (Throwable tr) {
            showStartupError(tr);
            return;
        }
        try {
            init();
        } catch (Throwable tr) {
            CrashLog.write(this, "main init", tr);
            showStartupError(tr);
        }
    }

    private void init() {

        Engine.start(this);
        db = new QueueDb(this);

        tabs = findViewById(R.id.tabs);
        list = findViewById(R.id.list);
        empty = findViewById(R.id.empty);
        settingsPanel = findViewById(R.id.settings_panel);
        tvEngine = findViewById(R.id.tv_engine_version);
        tvAbout = findViewById(R.id.tv_about);
        btnUpdate = findViewById(R.id.btn_update);
        clipboardCard = findViewById(R.id.clipboard_card);
        urlCard = findViewById(R.id.url_card);
        urlInput = findViewById(R.id.url_input);
        clipboardUrl = findViewById(R.id.clipboard_url);
        tvDiag = findViewById(R.id.tv_diag);
        tvCookies = findViewById(R.id.tv_cookies_status);
        tvCookieSites = findViewById(R.id.tv_cookies_sites);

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

            @Override
            public void onOpenDetail(QueueItem item) {
                ItemDetailActivity.open(MainActivity.this, item.id);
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

            @Override
            public void onOpenDetail(QueueItem item) {
                ItemDetailActivity.open(MainActivity.this, item.id);
            }
        });

        tabs.addTab(tabs.newTab().setText(R.string.tab_queue));
        tabs.addTab(tabs.newTab().setText(R.string.tab_history));
        tabs.addTab(tabs.newTab().setText(R.string.tab_settings));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                currentTab = tab.getPosition();
                if (urlCard != null) {
                    urlCard.setVisibility(tab.getPosition() == 2 ? View.GONE : View.VISIBLE);
                }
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

        if (urlInput != null) {
            urlInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
                @Override
                public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                    startTypedLink();
                    return true;
                }
            });
        }
        if (findViewById(R.id.btn_url_paste) != null) {
            findViewById(R.id.btn_url_paste).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pasteIntoField();
                }
            });
        }
        if (findViewById(R.id.btn_url_download) != null) {
            findViewById(R.id.btn_url_download).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startTypedLink();
                }
            });
        }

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

        findViewById(R.id.btn_clip_download).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (pendingClipUrl.isEmpty()) return;
                Diag.log(MainActivity.this, "clipboard suggestion accepted: " + pendingClipUrl);
                FormatSheetActivity.open(MainActivity.this, pendingClipUrl);
                hideClipboardCard();
            }
        });

        findViewById(R.id.btn_clip_dismiss).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!pendingClipUrl.isEmpty()) {
                    getSharedPreferences("a2dl", MODE_PRIVATE).edit()
                            .putString("dismissed_clip", pendingClipUrl).apply();
                }
                hideClipboardCard();
            }
        });

        findViewById(R.id.btn_diag_copy).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm == null) return;
                StringBuilder sb = new StringBuilder();
                for (String line : Diag.read(MainActivity.this)) sb.append(line).append('\n');
                cm.setPrimaryClip(ClipData.newPlainText("2A DL diag", sb.toString()));
                Toast.makeText(MainActivity.this, R.string.diag_copied, Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.btn_diag_clear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Diag.clear(MainActivity.this);
                getSharedPreferences("a2dl", MODE_PRIVATE).edit()
                        .remove("last_crash").remove("last_crash_at").apply();
                renderDiag();
            }
        });

        findViewById(R.id.btn_cookies_import).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("*/*");
                try {
                    startActivityForResult(pick, REQ_COOKIES);
                } catch (Throwable tr) {
                    Toast.makeText(MainActivity.this, R.string.cookies_import_failed, Toast.LENGTH_LONG).show();
                }
            }
        });

        findViewById(R.id.btn_cookies_login).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(MainActivity.this, LoginWebViewActivity.class));
                } catch (Throwable tr) {
                    Toast.makeText(MainActivity.this, "متصفح الدخول مشتغلش على الجهاز ده.",
                            Toast.LENGTH_LONG).show();
                }
            }
        });

        findViewById(R.id.btn_cookies_clear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Cookies.clear(MainActivity.this);
                Diag.log(MainActivity.this, "cookies cleared");
                refreshCookies();
                Toast.makeText(MainActivity.this, R.string.cookies_removed, Toast.LENGTH_SHORT).show();
            }
        });

        refreshCookies();
        setupConnections();
        setupLimits();
        // Re-arm the alarm for anything scheduled while the app was closed or the phone restarted.
        Scheduler.ensure(this);
        resumeInterrupted();

        Diag.log(this, "app start " + BuildConfig.VERSION_NAME + " (" + BuildConfig.APPLICATION_ID + ")");

        requestNotificationPermission();
        requestLegacyStoragePermission();
        bootstrapEngine();
        surfaceLastCrash();
    }

    @Override
    protected void onResume() {
        super.onResume();
        QueueBus.add(this);
        reload();
        checkClipboard();
        refreshCookies();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_COOKIES || resultCode != RESULT_OK || data == null) return;
        final Uri uri = data.getData();
        if (uri == null) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    ok = Cookies.importFrom(MainActivity.this, uri);
                } catch (Throwable tr) {
                    Diag.log(MainActivity.this, "cookies import failed: " + tr.getClass().getSimpleName());
                }
                final boolean imported = ok;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        refreshCookies();
                        Toast.makeText(MainActivity.this,
                                imported ? R.string.cookies_imported : R.string.cookies_import_failed,
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }, "a2dl-cookies").start();
    }

    private void setupConnections() {
        ChipGroup group = findViewById(R.id.chips_connections);
        if (group == null) return;
        group.removeAllViews();
        int current = Connections.get(this);
        for (final int choice : Connections.CHOICES) {
            Chip chip = (Chip) getLayoutInflater().inflate(R.layout.view_chip, group, false);
            chip.setId(View.generateViewId());
            chip.setText(choice == 1 ? "1 (بدون تعدد)" : String.valueOf(choice));
            chip.setTag(choice);
            chip.setCheckable(true);
            chip.setChecked(choice == current);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Connections.set(MainActivity.this, choice);
                    Diag.log(MainActivity.this, "connections=" + choice);
                }
            });
            group.addView(chip);
        }
    }

    private void setupLimits() {
        ChipGroup group = findViewById(R.id.chips_limits);
        if (group == null) return;
        group.removeAllViews();
        int current = Limits.get(this);
        for (final int kbps : Limits.CHOICES) {
            Chip chip = (Chip) getLayoutInflater().inflate(R.layout.view_chip, group, false);
            chip.setId(View.generateViewId());
            chip.setText(Limits.label(kbps));
            chip.setTag(kbps);
            chip.setCheckable(true);
            chip.setChecked(kbps == current);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Limits.set(MainActivity.this, kbps);
                    Diag.log(MainActivity.this, "limit=" + kbps);
                }
            });
            group.addView(chip);
        }
    }

    /** Items that were interrupted resume by themselves when the app comes back. */
    private void resumeInterrupted() {
        try {
            int interrupted = db.countByStatus(QueueItem.STATUS_INTERRUPTED);
            if (interrupted <= 0) return;
            int requeued = db.requeueInterrupted();
            Diag.log(this, "auto resume: " + requeued + " interrupted downloads");
            QueueService.start(this);
        } catch (Throwable tr) {
            Diag.log(this, "auto resume failed: " + tr.getClass().getSimpleName());
        }
    }

    private void refreshCookies() {
        if (tvCookies == null) return;
        try {
            if (Cookies.exists(this)) {
                long size = Cookies.size(this);
                String human = size >= 1024 ? (size / 1024) + " KB" : size + " B";
                tvCookies.setText(getString(R.string.cookies_status_imported, human)
                        + " · " + Cookies.cookieCount(this) + " كوكي");
                java.util.List<String> domains = Cookies.domains(this);
                if (tvCookieSites != null) {
                    tvCookieSites.setText(domains.isEmpty()
                            ? getString(R.string.cookies_sites_none)
                            : getString(R.string.cookies_sites,
                            android.text.TextUtils.join("، ", domains)));
                }
            } else {
                tvCookies.setText(R.string.cookies_status_missing);
                if (tvCookieSites != null) tvCookieSites.setText(R.string.cookies_sites_none);
            }
        } catch (Throwable ignored) {
        }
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
            renderDiag();
            return;
        }

        List<QueueItem> items;
        if (currentTab == TAB_QUEUE) maybeWarnNotifications();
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


    /** Last-resort screen: shows the failure instead of letting the app die. */
    private void showStartupError(Throwable error) {
        try {
            String report = CrashLog.buildReport(this, "startup", error);
            CrashLog.write(this, "startup", error);

            ScrollView scroll = new ScrollView(this);
            LinearLayout column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (16 * getResources().getDisplayMetrics().density);
            column.setPadding(pad, pad * 2, pad, pad);

            TextView heading = new TextView(this);
            heading.setText("2A DL مقفولش، بس حصل خطأ في البداية");
            heading.setTextSize(18);
            heading.setPadding(0, 0, 0, pad);
            column.addView(heading);

            TextView details = new TextView(this);
            details.setText(report);
            details.setTextSize(11);
            details.setTypeface(android.graphics.Typeface.MONOSPACE);
            details.setTextIsSelectable(true);
            column.addView(details);

            MaterialButton copy = new MaterialButton(this);
            copy.setText("نسخ التفاصيل");
            copy.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("2A DL crash", report));
                        Toast.makeText(MainActivity.this, R.string.diag_copied, Toast.LENGTH_SHORT).show();
                    }
                }
            });
            column.addView(copy);

            TextView where = new TextView(this);
            where.setText("الملف: Downloads/2A DL/" + CrashLog.FILE_NAME);
            where.setTextSize(12);
            column.addView(where);

            scroll.addView(column);
            setContentView(scroll);
        } catch (Throwable ignored) {
            // Nothing else to do; at least the app stays alive.
        }
    }

    /** Puts whatever link is on the clipboard into the field, so it can be edited first. */
    private void pasteIntoField() {
        try {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null || !clipboard.hasPrimaryClip()) {
                Toast.makeText(this, R.string.url_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                Toast.makeText(this, R.string.url_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            CharSequence text = clip.getItemAt(0).coerceToText(this);
            String raw = text == null ? "" : text.toString().trim();
            String url = FormatSheetActivity.firstUrl(raw);
            String value = url == null ? raw : url;
            if (value.isEmpty()) {
                Toast.makeText(this, R.string.url_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            if (urlInput != null) {
                urlInput.setText(value);
                urlInput.setSelection(value.length());
            }
            Diag.log(this, "clipboard pasted into field");
            Toast.makeText(this, R.string.url_pasted, Toast.LENGTH_SHORT).show();
        } catch (Throwable tr) {
            Diag.log(this, "paste failed: " + tr.getClass().getSimpleName());
        }
    }

    /** Opens the format sheet for whatever link is typed in the field. */
    private void startTypedLink() {
        try {
            String typed = urlInput == null || urlInput.getText() == null
                    ? "" : urlInput.getText().toString().trim();
            if (typed.isEmpty()) {
                Toast.makeText(this, R.string.url_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            String url = FormatSheetActivity.firstUrl(typed);
            if (url == null) {
                Toast.makeText(this, R.string.invalid_link, Toast.LENGTH_LONG).show();
                return;
            }
            Diag.log(this, "typed link: " + url);
            FormatSheetActivity.open(this, url);
        } catch (Throwable tr) {
            Diag.log(this, "typed link failed: " + tr.getClass().getSimpleName());
        }
    }

    private void checkClipboard() {
        try {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null || !clipboard.hasPrimaryClip()) {
                hideClipboardCard();
                return;
            }
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                hideClipboardCard();
                return;
            }
            CharSequence text = clip.getItemAt(0).coerceToText(this);
            String url = FormatSheetActivity.firstUrl(text == null ? null : text.toString());
            if (url == null) {
                hideClipboardCard();
                return;
            }
            String dismissed = getSharedPreferences("a2dl", MODE_PRIVATE)
                    .getString("dismissed_clip", "");
            if (url.equals(dismissed)) {
                hideClipboardCard();
                return;
            }
            pendingClipUrl = url;
            clipboardUrl.setText(url);
            clipboardCard.setVisibility(View.VISIBLE);
        } catch (Throwable tr) {
            Diag.log(this, "clipboard check failed: " + tr.getClass().getSimpleName());
        }
    }

    private void hideClipboardCard() {
        pendingClipUrl = "";
        if (clipboardCard != null) clipboardCard.setVisibility(View.GONE);
    }

    private void renderDiag() {
        if (tvDiag == null) return;
        List<String> entries = Diag.read(this);
        if (entries.isEmpty()) {
            tvDiag.setText(R.string.diag_empty);
            return;
        }
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(entries.size(), 15);
        for (int i = 0; i < limit; i++) {
            sb.append(entries.get(i)).append('\n');
        }
        tvDiag.setText(sb.toString().trim());
    }

    private boolean notificationHintShown = false;

    private void maybeWarnNotifications() {
        if (notificationHintShown) return;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        notificationHintShown = true;
        Toast.makeText(this, "الإشعارات مقفولة، فالتقدم هيتابع هنا في تاب الطابور.", Toast.LENGTH_LONG).show();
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

    private void surfaceLastCrash() {
        try {
            long at = getSharedPreferences("a2dl", MODE_PRIVATE).getLong("last_crash_at", 0);
            String what = getSharedPreferences("a2dl", MODE_PRIVATE).getString("last_crash", "");
            if (at <= 0 || System.currentTimeMillis() - at > 24L * 60 * 60 * 1000) return;
            Diag.log(this, "previous crash: " + what);
            if (tabs != null && tabs.getTabAt(TAB_SETTINGS) != null) {
                tabs.getTabAt(TAB_SETTINGS).select();
            }
            Toast.makeText(this, "التطبيق قفل آخر مرة. سجل التشخيص تحت.", Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
    }

    private void requestLegacyStoragePermission() {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) return;
        if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 43);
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
