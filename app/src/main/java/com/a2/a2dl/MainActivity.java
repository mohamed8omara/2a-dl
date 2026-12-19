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
import android.webkit.WebView;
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

import java.util.List;

/** Queue, downloads history and a small settings tab. */
public class MainActivity extends AppCompatActivity implements QueueBus.Listener {

    private static final int TAB_DOWNLOADS = 0;
    private static final int TAB_BROWSE = 1;
    private static final int TAB_QUEUES = 2;
    private static final int TAB_SETTINGS = 3;

    private static final int FILTER_ALL = 0;
    private static final int FILTER_ACTIVE = 1;
    private static final int FILTER_DONE = 2;
    private static final int FILTER_FAILED = 3;
    private static final int REQ_COOKIES = 51;

    private View panelDownloads;
    private View panelQueues;
    private RecyclerView queuesList;
    private TextView queuesEmpty;
    private TextView tvDownloadsCount;
    private TextView tvQueuesCount;
    private ChipGroup chipsFilter;
    private static final String BLANK_PAGE = "about:blank";

    private com.google.android.material.bottomsheet.BottomSheetDialog linkSheet;
    private View linkSheetView;
    private QueueAdapter downloadsAdapter;
    private int currentFilter = FILTER_ALL;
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
    private SelectionBar selBarDownloads;
    private SelectionBar selBarQueues;
    private final java.util.Set<Long> selected = new java.util.HashSet<>();
    private boolean selecting;
    private List<QueueItem> visibleDownloads = new java.util.ArrayList<>();
    private List<QueueItem> visibleQueues = new java.util.ArrayList<>();
    private long currentQueue = 1L;
    private int currentTab = TAB_DOWNLOADS;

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

        panelDownloads = findViewById(R.id.panel_downloads);
        panelQueues = findViewById(R.id.panel_queues);
        queuesList = findViewById(R.id.queues_list);
        queuesEmpty = findViewById(R.id.queues_empty);
        tvDownloadsCount = findViewById(R.id.tv_downloads_count);
        tvQueuesCount = findViewById(R.id.tv_queues_count);
        chipsFilter = findViewById(R.id.chips_filter);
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
            public void onOpen(QueueItem item) {
                openFinished(item);
            }

            @Override
            public void onOpenDetail(QueueItem item) {
                ItemDetailActivity.open(MainActivity.this, item.id);
            }

            @Override
            public void onLongPress(QueueItem item) {
                beginSelection(item.id);
            }

            @Override
            public void onToggle(QueueItem item) {
                toggleSelection(item.id);
            }

            @Override
            public void onPlay(QueueItem item) {
                Play.open(MainActivity.this, item);
            }
        });

        downloadsAdapter = new QueueAdapter(new QueueAdapter.Actions() {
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
            public void onOpen(QueueItem item) {
                openFinished(item);
            }

            @Override
            public void onOpenDetail(QueueItem item) {
                ItemDetailActivity.open(MainActivity.this, item.id);
            }

            @Override
            public void onLongPress(QueueItem item) {
                beginSelection(item.id);
            }

            @Override
            public void onToggle(QueueItem item) {
                toggleSelection(item.id);
            }

            @Override
            public void onPlay(QueueItem item) {
                Play.open(MainActivity.this, item);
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

            @Override
            public void onLongPress(QueueItem item) {
                beginSelection(item.id);
            }

            @Override
            public void onToggle(QueueItem item) {
                toggleSelection(item.id);
            }

            @Override
            public void onPlay(QueueItem item) {
                Play.open(MainActivity.this, item);
            }
        });

        selBarDownloads = findViewById(R.id.sel_bar_downloads);
        selBarQueues = findViewById(R.id.sel_bar_queues);
        if (selBarDownloads != null) selBarDownloads.setListener(selectionListener());
        if (selBarQueues != null) selBarQueues.setListener(selectionListener());

        setupBottomBar();
        setupNewLinkSheet();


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
                Diag.log(MainActivity.this, "clipboard suggestion accepted: " + Diag.link(pendingClipUrl));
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
        Update.autoCheck(this);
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

    // ---- settings ----------------------------------------------------------

    private void buildSettings() {
        LinearLayout container = findViewById(R.id.settings_rows);
        if (container == null) return;
        SettingsView.build(this, container, new SettingsView.Host() {
            @Override
            public String valueTheme() {
                return Theme.label(MainActivity.this, Theme.get(MainActivity.this));
            }

            @Override
            public String valueConcurrency() {
                return Concurrency.label(MainActivity.this, Concurrency.get(MainActivity.this));
            }

            @Override
            public String valueSpeedLimit() {
                return Limits.label(Limits.get(MainActivity.this));
            }

            @Override
            public String valueSaveLocation() {
                return getString(R.string.settings_folder_value);
            }

            @Override
            public String valueEngine() {
                return tvEngine == null ? "" : String.valueOf(tvEngine.getText());
            }

            @Override
            public String valueConnections() {
                return String.valueOf(Connections.get(MainActivity.this));
            }

            @Override
            public String valueCookies() {
                if (tvCookies == null) return "";
                String text = String.valueOf(tvCookies.getText());
                return text.length() > 24 ? text.substring(0, 24) + "…" : text;
            }

            @Override
            public String valueAbout() {
                return getString(R.string.about_version, BuildConfig.VERSION_NAME);
            }

            @Override
            public String valueUpdate() {
                return Update.statusLine(MainActivity.this);
            }

            @Override
            public void onCheckUpdates() {
                Update.check(MainActivity.this, true);
            }

            @Override
            public boolean autoUpdate() {
                return Update.autoEnabled(MainActivity.this);
            }

            @Override
            public void onAutoUpdate(boolean value) {
                Update.setAutoEnabled(MainActivity.this, value);
                buildSettings();
            }

            @Override
            public boolean wifiOnly() {
                return NetRules.wifiOnly(MainActivity.this);
            }

            @Override
            public boolean sponsorBlock() {
                return SponsorBlock.isOn(MainActivity.this);
            }

            @Override
            public void onSponsorBlock(boolean value) {
                SponsorBlock.setOn(MainActivity.this, value);
                buildSettings();
            }

            @Override
            public String valueSponsorCategories() {
                StringBuilder out = new StringBuilder();
                for (String category : SponsorBlock.categories(MainActivity.this)) {
                    if (out.length() > 0) out.append("، ");
                    out.append(getString(SponsorBlock.labelRes(category)));
                }
                return out.toString();
            }

            @Override
            public void onSponsorCategories() {
                final java.util.List<String> all = java.util.Arrays.asList(SponsorBlock.ALL_CATEGORIES);
                final java.util.List<String> chosen = SponsorBlock.categories(MainActivity.this);
                String[] labels = new String[all.size()];
                boolean[] checked = new boolean[all.size()];
                for (int i = 0; i < all.size(); i++) {
                    labels[i] = getString(SponsorBlock.labelRes(all.get(i)));
                    checked[i] = chosen.contains(all.get(i));
                }
                new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.sb_categories)
                        .setMultiChoiceItems(labels, checked,
                                new android.content.DialogInterface.OnMultiChoiceClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface dialog,
                                                        int which, boolean isChecked) {
                                        checked[which] = isChecked;
                                    }
                                })
                        .setPositiveButton(R.string.action_save,
                                new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface dialog,
                                                        int which) {
                                        java.util.List<String> picked = new java.util.ArrayList<>();
                                        for (int i = 0; i < all.size(); i++) {
                                            if (checked[i]) picked.add(all.get(i));
                                        }
                                        if (picked.isEmpty()) picked.add("sponsor");
                                        SponsorBlock.setCategories(MainActivity.this, picked);
                                        buildSettings();
                                    }
                                })
                        .setNegativeButton(R.string.action_cancel, null)
                        .show();
            }

            @Override
            public String valueSponsorCache() {
                return SponsorBlock.cacheSummary(MainActivity.this);
            }

            @Override
            public boolean foldersByType() {
                return Folders.byType(MainActivity.this);
            }

            @Override
            public void onTheme() {
                final int[] modes = new int[]{Theme.LIGHT, Theme.DARK, Theme.SYSTEM};
                String[] labels = new String[modes.length];
                int checked = 0;
                int current = Theme.get(MainActivity.this);
                for (int i = 0; i < modes.length; i++) {
                    labels[i] = Theme.label(MainActivity.this, modes[i]);
                    if (modes[i] == current) checked = i;
                }
                new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.settings_theme)
                        .setSingleChoiceItems(labels, checked, new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                Theme.set(MainActivity.this, modes[which]);
                                dialog.dismiss();
                                recreate();
                            }
                        })
                        .show();
            }

            @Override
            public void onConcurrency() {
                final int[] values = Concurrency.CHOICES;
                String[] labels = new String[values.length];
                int checked = 0;
                int current = Concurrency.get(MainActivity.this);
                for (int i = 0; i < values.length; i++) {
                    labels[i] = Concurrency.label(MainActivity.this, values[i]);
                    if (values[i] == current) checked = i;
                }
                new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.settings_concurrency)
                        .setSingleChoiceItems(labels, checked, new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                Concurrency.set(MainActivity.this, values[which]);
                                Queues main = db.queue(1);
                                main.concurrency = values[which];
                                db.updateQueue(main);
                                dialog.dismiss();
                                QueueService.start(MainActivity.this);
                                reload();
                            }
                        })
                        .show();
            }

            @Override
            public void onSpeedLimit() {
                final int[] values = Limits.CHOICES;
                String[] labels = new String[values.length];
                int checked = 0;
                int current = Limits.get(MainActivity.this);
                for (int i = 0; i < values.length; i++) {
                    labels[i] = Limits.label(values[i]);
                    if (values[i] == current) checked = i;
                }
                new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.settings_limit)
                        .setSingleChoiceItems(labels, checked, new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                Limits.set(MainActivity.this, values[which]);
                                dialog.dismiss();
                                reload();
                            }
                        })
                        .show();
            }

            @Override
            public void onSaveLocation() {
                new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.settings_folder)
                        .setMessage(getString(R.string.settings_folder_value))
                        .setPositiveButton(R.string.ok, null)
                        .show();
            }

            @Override
            public void onEngine() {
                View update = findViewById(R.id.btn_update);
                if (update != null) update.performClick();
            }

            @Override
            public void onConnections() {
                View import1 = findViewById(R.id.btn_cookies_import);
                if (import1 != null) import1.performClick();
            }

            @Override
            public void onCookies() {
                View login = findViewById(R.id.btn_cookies_login);
                if (login != null) login.performClick();
            }

            @Override
            public void onAbout() {
                new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.about_title)
                        .setMessage(tvAbout == null ? "" : String.valueOf(tvAbout.getText()))
                        .setPositiveButton(R.string.ok, null)
                        .show();
            }

            @Override
            public void onDiag() {
                new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.diag_title)
                        .setMessage(tvDiag == null ? "" : String.valueOf(tvDiag.getText()))
                        .setPositiveButton(R.string.ok, null)
                        .show();
            }

            @Override
            public void onWifiOnly(boolean value) {
                NetRules.setWifiOnly(MainActivity.this, value);
                Diag.log(MainActivity.this, "wifi_only=" + value);
                if (!value) QueueService.start(MainActivity.this);
                reload();
            }

            @Override
            public void onFoldersByType(boolean value) {
                Folders.setByType(MainActivity.this, value);
                Diag.log(MainActivity.this, "folders_by_type=" + value);
                reload();
            }
        });
    }

    // ---- queues ------------------------------------------------------------

    /** The queue chips and the card of the queue being looked at. */
    private void renderQueueBar() {
        try {
            java.util.List<Queues> all = db.queues();
            boolean known = false;
            for (Queues q : all) {
                if (q.id == currentQueue) known = true;
            }
            if (!known) currentQueue = all.get(0).id;

            ChipGroup chips = findViewById(R.id.chips_queues);
            if (chips != null) {
                chips.removeAllViews();
                for (final Queues queue : all) {
                    Chip chip = (Chip) getLayoutInflater().inflate(R.layout.view_chip, chips, false);
                    chip.setId(View.generateViewId());
                    chip.setText(queue.name + " · " + db.pendingCount(queue.id));
                    chip.setCheckable(true);
                    chip.setChecked(queue.id == currentQueue);
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            currentQueue = queue.id;
                            reload();
                        }
                    });
                    chip.setOnLongClickListener(new View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(View v) {
                            queueActions(queue);
                            return true;
                        }
                    });
                    chips.addView(chip);
                }
                Chip add = (Chip) getLayoutInflater().inflate(R.layout.view_chip, chips, false);
                add.setId(View.generateViewId());
                add.setText(R.string.queue_add);
                add.setCheckable(false);
                add.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        newQueueDialog();
                    }
                });
                chips.addView(add);
            }

            final Queues queue = db.queue(currentQueue);
            TextView name = findViewById(R.id.queue_name);
            TextView count = findViewById(R.id.queue_count);
            TextView concurrency = findViewById(R.id.queue_concurrency);
            if (name != null) name.setText(queue.name);
            if (count != null) count.setText(getString(R.string.queue_items, db.pendingCount(queue.id)));
            if (concurrency != null) concurrency.setText(String.valueOf(queue.concurrency));

            wire(R.id.queue_minus, new Runnable() {
                @Override
                public void run() {
                    queue.concurrency = Math.max(1, queue.concurrency - 1);
                    db.updateQueue(queue);
                    reload();
                }
            });
            wire(R.id.queue_plus, new Runnable() {
                @Override
                public void run() {
                    queue.concurrency = Math.min(3, queue.concurrency + 1);
                    db.updateQueue(queue);
                    reload();
                }
            });
            MaterialButton wifi = findViewById(R.id.queue_wifi);
            if (wifi != null) {
                wifi.setText(queue.wifiOnly ? R.string.queue_wifi_on : R.string.queue_wifi_off);
                wifi.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        queue.wifiOnly = !queue.wifiOnly;
                        db.updateQueue(queue);
                        QueueService.start(MainActivity.this);
                        reload();
                    }
                });
            }
            MaterialButton start = findViewById(R.id.queue_start);
            if (start != null) {
                start.setText(queue.startsNow() ? getString(R.string.queue_now) : when(queue.startAt));
                start.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        pickStartTime(queue);
                    }
                });
            }
            MaterialButton runNow = findViewById(R.id.queue_run_now);
            if (runNow != null) {
                runNow.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        queue.startAt = 0;
                        db.updateQueue(queue);
                        for (QueueItem item : db.pending()) {
                            if (item.queueId == queue.id
                                    && QueueItem.STATUS_WAITING_NETWORK.equals(item.status)) {
                                db.setStatus(item.id, QueueItem.STATUS_QUEUED);
                            }
                        }
                        QueueService.start(MainActivity.this);
                        reload();
                    }
                });
            }
        } catch (Throwable tr) {
            Diag.log(this, "queue bar failed: " + tr.getClass().getSimpleName());
        }
    }

    private void wire(int id, final Runnable action) {
        View view = findViewById(id);
        if (view == null) return;
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
    }

    private String when(long ts) {
        return new java.text.SimpleDateFormat("d MMM · HH:mm", new java.util.Locale("ar"))
                .format(new java.util.Date(ts));
    }

    private void pickStartTime(final Queues queue) {
        final java.util.Calendar calendar = java.util.Calendar.getInstance();
        new android.app.TimePickerDialog(this, new android.app.TimePickerDialog.OnTimeSetListener() {
            @Override
            public void onTimeSet(android.widget.TimePicker view, int hour, int minute) {
                java.util.Calendar chosen = java.util.Calendar.getInstance();
                chosen.set(java.util.Calendar.HOUR_OF_DAY, hour);
                chosen.set(java.util.Calendar.MINUTE, minute);
                chosen.set(java.util.Calendar.SECOND, 0);
                if (chosen.getTimeInMillis() <= System.currentTimeMillis()) {
                    chosen.add(java.util.Calendar.DAY_OF_YEAR, 1);
                }
                queue.startAt = chosen.getTimeInMillis();
                db.updateQueue(queue);
                Scheduler.ensure(MainActivity.this);
                reload();
            }
        }, calendar.get(java.util.Calendar.HOUR_OF_DAY), calendar.get(java.util.Calendar.MINUTE), true).show();
    }

    private void newQueueDialog() {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint(R.string.queue_new_hint);
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.queue_new)
                .setView(input)
                .setPositiveButton(R.string.ok, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        String name = input.getText().toString().trim();
                        if (name.isEmpty()) return;
                        long id = db.createQueue(name);
                        currentQueue = id;
                        reload();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void queueActions(final Queues queue) {
        final boolean main = queue.id == 1;
        String[] items = main
                ? new String[]{getString(R.string.queue_rename)}
                : new String[]{getString(R.string.queue_rename), getString(R.string.queue_delete)};
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(queue.name)
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        if (which == 0) renameQueue(queue);
                        else {
                            db.deleteQueue(queue.id);
                            if (currentQueue == queue.id) currentQueue = 1;
                            reload();
                        }
                    }
                })
                .show();
    }

    private void renameQueue(final Queues queue) {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setText(queue.name);
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.queue_rename)
                .setView(input)
                .setPositiveButton(R.string.ok, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        String name = input.getText().toString().trim();
                        if (name.isEmpty()) return;
                        queue.name = name;
                        db.updateQueue(queue);
                        reload();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void bulkMove() {
        final java.util.List<QueueItem> items = selectedItems();
        final java.util.List<Queues> all = db.queues();
        exitSelection();
        if (items.isEmpty()) return;
        String[] labels = new String[all.size()];
        for (int i = 0; i < all.size(); i++) labels[i] = all.get(i).name;
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.queue_move)
                .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        long target = all.get(which).id;
                        for (QueueItem item : items) db.setQueue(item.id, target);
                        currentQueue = target;
                        selectTab(TAB_QUEUES);
                        QueueService.start(MainActivity.this);
                    }
                })
                .show();
    }

    // ---- selection ---------------------------------------------------------

    private SelectionBar.Listener selectionListener() {
        return new SelectionBar.Listener() {
            @Override
            public void onClose() {
                exitSelection();
            }

            @Override
            public void onSelectAll() {
                selectAllVisible();
            }

            @Override
            public void onPause() {
                bulkPause();
            }

            @Override
            public void onRetry() {
                bulkRetry();
            }

            @Override
            public void onShare() {
                bulkShare();
            }

            @Override
            public void onDelete() {
                bulkDelete();
            }

            @Override
            public void onOpen() {
                bulkOpen();
            }

            @Override
            public void onPlay() {
                bulkPlay();
            }

            @Override
            public void onMove() {
                bulkMove();
            }
        };
    }

    private void beginSelection(long id) {
        selecting = true;
        selected.add(id);
        applySelection();
    }

    private void toggleSelection(long id) {
        if (!selecting) {
            beginSelection(id);
            return;
        }
        if (!selected.remove(id)) selected.add(id);
        if (selected.isEmpty()) {
            exitSelection();
            return;
        }
        applySelection();
    }

    private void exitSelection() {
        selecting = false;
        selected.clear();
        applySelection();
    }

    private void selectAllVisible() {
        selected.clear();
        for (QueueItem item : currentVisible()) selected.add(item.id);
        applySelection();
    }

    private List<QueueItem> currentVisible() {
        return currentTab == TAB_QUEUES ? visibleQueues : visibleDownloads;
    }

    private List<QueueItem> selectedItems() {
        List<QueueItem> out = new java.util.ArrayList<>();
        try {
            for (QueueItem item : db.all()) {
                if (selected.contains(item.id)) out.add(item);
            }
        } catch (Throwable tr) {
            Diag.log(this, "selection read failed: " + tr.getClass().getSimpleName());
        }
        return out;
    }

    private void applySelection() {
        if (downloadsAdapter != null) downloadsAdapter.setSelection(selecting, selected);
        if (queueAdapter != null) queueAdapter.setSelection(selecting, selected);
        if (historyAdapter != null) historyAdapter.setSelection(selecting, selected);

        boolean canPause = false;
        boolean canRetry = false;
        boolean canShare = false;
        for (QueueItem item : selectedItems()) {
            if (isRunning(item)) canPause = true;
            if (canRetryItem(item)) canRetry = true;
            if (QueueItem.STATUS_DONE.equals(item.status) && item.fileUri != null
                    && !item.fileUri.isEmpty()) {
                canShare = true;
            }
        }
        List<QueueItem> chosen = selectedItems();
        boolean canOpen = chosen.size() == 1
                && QueueItem.STATUS_DONE.equals(chosen.get(0).status)
                && chosen.get(0).fileUri != null && !chosen.get(0).fileUri.isEmpty();
        boolean canPlay = chosen.size() == 1 && Play.canPlay(chosen.get(0));
        int count = selected.size();
        int total = currentVisible().size();
        if (selBarDownloads != null) {
            selBarDownloads.update(selecting, count, total, canPause, canRetry, canShare, count > 0,
                    canOpen, canPlay);
        }
        if (selBarQueues != null) {
            selBarQueues.update(selecting, count, total, canPause, canRetry, canShare, count > 0,
                    canOpen, canPlay);
        }
    }

    private boolean isRunning(QueueItem item) {
        return QueueItem.STATUS_ACTIVE.equals(item.status)
                || QueueItem.STATUS_QUEUED.equals(item.status)
                || QueueItem.STATUS_PAUSED.equals(item.status)
                || QueueItem.STATUS_INTERRUPTED.equals(item.status);
    }

    private boolean canRetryItem(QueueItem item) {
        return QueueItem.STATUS_ERROR.equals(item.status)
                || QueueItem.STATUS_CANCELED.equals(item.status)
                || QueueItem.STATUS_INTERRUPTED.equals(item.status)
                || QueueItem.STATUS_PAUSED.equals(item.status);
    }

    private void bulkPause() {
        List<QueueItem> items = selectedItems();
        exitSelection();
        for (QueueItem item : items) {
            if (isRunning(item)) sendAction(QueueService.ACTION_PAUSE, item.id);
        }
        reload();
    }

    private void bulkRetry() {
        List<QueueItem> items = selectedItems();
        exitSelection();
        for (QueueItem item : items) {
            if (canRetryItem(item)) sendAction(QueueService.ACTION_RETRY, item.id);
        }
        reload();
    }

    private void bulkDelete() {
        List<QueueItem> items = selectedItems();
        exitSelection();
        for (QueueItem item : items) {
            try {
                if (isRunning(item)) sendAction(QueueService.ACTION_CANCEL, item.id);
                db.delete(item.id);
            } catch (Throwable tr) {
                Diag.log(this, "delete failed: " + tr.getClass().getSimpleName());
            }
        }
        reload();
    }

    private void bulkOpen() {
        List<QueueItem> items = selectedItems();
        exitSelection();
        if (items.size() == 1) openFinished(items.get(0));
    }

    private void bulkPlay() {
        List<QueueItem> items = selectedItems();
        exitSelection();
        if (items.size() == 1) Play.open(this, items.get(0));
    }

    private void bulkShare() {
        List<QueueItem> items = selectedItems();
        java.util.ArrayList<Uri> uris = new java.util.ArrayList<>();
        String mime = "*/*";
        for (QueueItem item : items) {
            if (!QueueItem.STATUS_DONE.equals(item.status)) continue;
            if (item.fileUri == null || item.fileUri.isEmpty()) continue;
            uris.add(Uri.parse(item.fileUri));
            mime = Media.mimeOf(item.title);
        }
        exitSelection();
        if (uris.isEmpty()) return;
        try {
            Intent share;
            if (uris.size() == 1) {
                share = new Intent(Intent.ACTION_SEND)
                        .setType(mime)
                        .putExtra(Intent.EXTRA_STREAM, uris.get(0));
            } else {
                share = new Intent(Intent.ACTION_SEND_MULTIPLE)
                        .setType(mime)
                        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            }
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, getString(R.string.action_share)));
        } catch (Throwable tr) {
            Diag.log(this, "share failed: " + tr.getClass().getSimpleName());
        }
    }

    private void sendAction(String action, long id) {
        Intent intent = new Intent(this, QueueService.class)
                .setAction(action)
                .putExtra(QueueService.EXTRA_ID, id);
        startService(intent);
        reload();
    }

    private void reload() {
        boolean downloads = currentTab == TAB_DOWNLOADS;
        boolean browse = currentTab == TAB_BROWSE;
        boolean queues = currentTab == TAB_QUEUES;
        boolean settings = currentTab == TAB_SETTINGS;

        if (panelDownloads != null) panelDownloads.setVisibility(downloads ? View.VISIBLE : View.GONE);
        if (panelQueues != null) panelQueues.setVisibility(queues ? View.VISIBLE : View.GONE);
        settingsPanel.setVisibility(settings ? View.VISIBLE : View.GONE);
        updateNavSelection();

        if (settings) {
            renderDiag();
            refreshCookies();
            buildSettings();
            return;
        }

        if (queues) {
            List<QueueItem> pending = new java.util.ArrayList<>();
            for (QueueItem item : db.pending()) {
                if (item.queueId == currentQueue) pending.add(item);
            }
            if (tvQueuesCount != null) {
                tvQueuesCount.setText(getString(R.string.queues_count, pending.size()));
            }
            visibleQueues = pending;
            renderQueueBar();
            if (queuesList != null) {
                queueAdapter.submitGrouped(groupSections(pending));
            }
            applySelection();
            if (queuesEmpty != null) {
                queuesEmpty.setVisibility(pending.isEmpty() ? View.VISIBLE : View.GONE);
            }
            return;
        }

        maybeWarnNotifications();
        List<QueueItem> shown = filterItems(db.all());
        visibleDownloads = shown;
        if (downloadsAdapter != null) downloadsAdapter.submit(shown);
        if (tvDownloadsCount != null) {
            tvDownloadsCount.setText(getString(R.string.downloads_count, shown.size()));
        }
        empty.setText(emptyTextForFilter());
        empty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        applySelection();
    }

    private List<QueueItem> filterItems(List<QueueItem> all) {
        List<QueueItem> out = new java.util.ArrayList<>();
        if (all == null) return out;
        for (QueueItem item : all) {
            if (currentFilter == FILTER_ACTIVE) {
                boolean running = QueueItem.STATUS_ACTIVE.equals(item.status)
                        || QueueItem.STATUS_QUEUED.equals(item.status)
                        || QueueItem.STATUS_PAUSED.equals(item.status)
                        || QueueItem.STATUS_INTERRUPTED.equals(item.status);
                if (!running) continue;
            } else if (currentFilter == FILTER_DONE) {
                if (!QueueItem.STATUS_DONE.equals(item.status)) continue;
            } else if (currentFilter == FILTER_FAILED) {
                if (!QueueItem.STATUS_ERROR.equals(item.status)
                        && !QueueItem.STATUS_CANCELED.equals(item.status)) continue;
            }
            out.add(item);
        }
        return out;
    }

    private int emptyTextForFilter() {
        if (currentFilter == FILTER_ACTIVE) return R.string.downloads_empty_active;
        if (currentFilter == FILTER_DONE) return R.string.downloads_empty_done;
        if (currentFilter == FILTER_FAILED) return R.string.downloads_empty_failed;
        return R.string.downloads_empty_all;
    }

    /** Active, waiting and scheduled rows with a small heading in front of each group. */
    private List<Object> groupSections(List<QueueItem> pending) {
        List<Object> rows = new java.util.ArrayList<>();
        List<QueueItem> active = new java.util.ArrayList<>();
        List<QueueItem> waiting = new java.util.ArrayList<>();
        List<QueueItem> scheduled = new java.util.ArrayList<>();
        if (pending != null) {
            for (QueueItem item : pending) {
                if (QueueItem.STATUS_ACTIVE.equals(item.status)) active.add(item);
                else if (item.isWaitingForSchedule()) scheduled.add(item);
                else waiting.add(item);
            }
        }
        if (!active.isEmpty()) {
            rows.add(getString(R.string.queues_active));
            rows.addAll(active);
        }
        if (!waiting.isEmpty()) {
            rows.add(getString(R.string.queues_waiting));
            rows.addAll(waiting);
        }
        if (!scheduled.isEmpty()) {
            rows.add(getString(R.string.queues_scheduled));
            rows.addAll(scheduled);
        }
        return rows;
    }

    private void setupBottomBar() {
        findViewById(R.id.nav_downloads).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(TAB_DOWNLOADS);
            }
        });
        findViewById(R.id.nav_browse).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(TAB_BROWSE);
            }
        });
        findViewById(R.id.nav_queues).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(TAB_QUEUES);
            }
        });
        findViewById(R.id.nav_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(TAB_SETTINGS);
            }
        });
        findViewById(R.id.nav_new).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showNewLinkSheet();
            }
        });
        findViewById(R.id.btn_all_downloads).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(MainActivity.this, AllDownloadsActivity.class));
                } catch (Throwable tr) {
                    Diag.log(MainActivity.this, "all downloads failed: " + tr.getClass().getSimpleName());
                }
            }
        });
        if (chipsFilter != null) {
            chipsFilter.setOnCheckedStateChangeListener(new ChipGroup.OnCheckedStateChangeListener() {
                @Override
                public void onCheckedChanged(@NonNull ChipGroup group, @NonNull List<Integer> checkedIds) {
                    if (checkedIds.isEmpty()) return;
                    int id = checkedIds.get(0);
                    if (id == R.id.chip_active) currentFilter = FILTER_ACTIVE;
                    else if (id == R.id.chip_done) currentFilter = FILTER_DONE;
                    else if (id == R.id.chip_failed) currentFilter = FILTER_FAILED;
                    else currentFilter = FILTER_ALL;
                    if (currentTab == TAB_DOWNLOADS) reload();
                }
            });
        }
        if (queuesList != null) {
            queuesList.setLayoutManager(new LinearLayoutManager(this));
            queuesList.setAdapter(queueAdapter);
        }
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(downloadsAdapter);
    }

    private void setupNewLinkSheet() {
        try {
            linkSheetView = getLayoutInflater().inflate(R.layout.sheet_new_link, null);
            linkSheet = new com.google.android.material.bottomsheet.BottomSheetDialog(this);
            linkSheet.setContentView(linkSheetView);
            urlCard = linkSheetView.findViewById(R.id.url_card);
            urlInput = linkSheetView.findViewById(R.id.url_input);
            if (urlInput != null) {
                urlInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
                    @Override
                    public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                        startTypedLink();
                        return true;
                    }
                });
            }
            View paste = linkSheetView.findViewById(R.id.btn_url_paste);
            if (paste != null) {
                paste.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        pasteIntoField();
                    }
                });
            }
            View go = linkSheetView.findViewById(R.id.btn_url_download);
            if (go != null) {
                go.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startTypedLink();
                    }
                });
            }
        } catch (Throwable tr) {
            Diag.log(this, "new link sheet setup failed: " + tr.getClass().getSimpleName());
        }
    }

    private void showNewLinkSheet() {
        try {
            if (linkSheet == null) setupNewLinkSheet();
            if (linkSheet != null && !linkSheet.isShowing()) linkSheet.show();
        } catch (Throwable tr) {
            Diag.log(this, "new link sheet failed: " + tr.getClass().getSimpleName());
        }
    }

    private void selectTab(int tab) {
        if (selecting && tab != currentTab) exitSelection();
        currentTab = tab;
        reload();
    }

    private void updateNavSelection() {
        setNavSelected(R.id.nav_downloads, R.id.nav_downloads_icon, R.id.nav_downloads_label,
                currentTab == TAB_DOWNLOADS);
        setNavSelected(R.id.nav_browse, R.id.nav_browse_icon, R.id.nav_browse_label,
                currentTab == TAB_BROWSE);
        setNavSelected(R.id.nav_queues, R.id.nav_queues_icon, R.id.nav_queues_label,
                currentTab == TAB_QUEUES);
        setNavSelected(R.id.nav_settings, R.id.nav_settings_icon, R.id.nav_settings_label,
                currentTab == TAB_SETTINGS);
    }

    private void setNavSelected(int navId, int iconId, int labelId, boolean selected) {
        View nav = findViewById(navId);
        if (nav != null) nav.setSelected(selected);
        View icon = findViewById(iconId);
        if (icon != null) icon.setSelected(selected);
        View label = findViewById(labelId);
        if (label != null) label.setSelected(selected);
    }

    /** Opens a finished download from the list, or its detail screen when the file is gone. */
    private void openFinished(QueueItem item) {
        if (item == null) return;
        if (QueueItem.STATUS_DONE.equals(item.status) && item.fileUri != null
                && !item.fileUri.isEmpty()) {
            try {
                Intent view = new Intent(Intent.ACTION_VIEW);
                view.setDataAndType(android.net.Uri.parse(item.fileUri), "*/*");
                view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(view);
                return;
            } catch (Throwable tr) {
                Diag.log(this, "open failed: " + tr.getClass().getSimpleName());
            }
        }
        ItemDetailActivity.open(this, item.id);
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
            Diag.log(this, "typed link: " + Diag.link(url));
            if (linkSheet != null && linkSheet.isShowing()) linkSheet.dismiss();
            FormatSheetActivity.open(this, url);
        } catch (Throwable tr) {
            Diag.log(this, "typed link failed: " + tr.getClass().getSimpleName());
        }
    }

    /** The in-app browser: browse, sign in, then send the page straight to the download sheet. */
    private void wireBrowserButton(int id, final Runnable action) {
        View view = findViewById(id);
        if (view == null) return;
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    action.run();
                } catch (Throwable tr) {
                    Diag.log(MainActivity.this, "browser action failed: " + tr.getClass().getSimpleName());
                }
            }
        });
    }

    /** One tile on the browse home: the site's icon over its name, or the add tile. */
    /** The one-line protection status under the visits. */
    /** The line under the sheet title: the day's counts, or one plain line when nothing was blocked. */
    private String statusLine(String site) {
        if (site == null) return getString(R.string.browser_need_page);
        int[] counts = Blocking.today(this);
        if (counts[0] + counts[1] + counts[2] == 0) {
            return getString(R.string.browser_blocked_none);
        }
        String raw = getResources().getString(R.string.browser_blocked_here);
        return String.format(java.util.Locale.US, raw, counts[0], counts[1], counts[2]);
    }

    /** The counter on the tab button. */
    /** Four tiles to a row, every one the same size, with «إضافة» last. */
    /** Recent visits as cards: icon, title, domain, when, and how often. */
    /** A typed address, a bare domain, or a search. */
    static String addressOf(String typed) {
        if (typed == null) return "";
        String value = typed.trim();
        if (value.isEmpty()) return value;
        if (value.startsWith("http://") || value.startsWith("https://")) return value;
        if (value.contains(" ") || !value.contains(".")) {
            return "https://www.google.com/search?q=" + android.net.Uri.encode(value);
        }
        return "https://" + value;
    }

    /**
     * Private browsing runs in its own process with its own WebView data directory. That
     * separation needs API 28; below it the two would share one cookie store, so it is not
     * offered there at all rather than offered with a promise it cannot keep.
     */
    /** How many hosts are loaded across the three lists. */
    private int totalEntries() {
        return Blocking.entries(this, Blocking.Kind.ADS)
                + Blocking.entries(this, Blocking.Kind.TRACKERS)
                + Blocking.entries(this, Blocking.Kind.MALWARE);
    }

    private void showListState(TextView view) {
        long when = Blocking.lastUpdate(this);
        if (when == 0L) {
            view.setText(String.format(java.util.Locale.US,
                    getResources().getString(R.string.protect_update_never), totalEntries()));
        } else {
            String date = new java.text.SimpleDateFormat("d MMM", new java.util.Locale("ar"))
                    .format(new java.util.Date(when));
            view.setText(String.format(java.util.Locale.US,
                    getResources().getString(R.string.protect_update_at), date, totalEntries()));
        }
    }

    /** Saves this site's cookies (unless private) and opens the download sheet for a link. */
    /** A playlist link: the whole list, a pick from it, or just the one video. */
    private void showPlaylistPicker(final java.util.List<QueueItem> entries) {
        final String[] labels = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            QueueItem item = entries.get(i);
            labels[i] = item.title == null || item.title.isEmpty() ? item.url : item.title;
        }
        final boolean[] chosen = new boolean[entries.size()];
        java.util.Arrays.fill(chosen, true);
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(getString(R.string.playlist_count, entries.size()))
                .setMultiChoiceItems(labels, chosen, new android.content.DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which, boolean isChecked) {
                        chosen[which] = isChecked;
                    }
                })
                .setPositiveButton(R.string.playlist_download, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        java.util.List<QueueItem> picked = new java.util.ArrayList<>();
                        for (int i = 0; i < entries.size(); i++) {
                            if (chosen[i]) picked.add(entries.get(i));
                        }
                        if (picked.isEmpty()) return;
                        enqueuePlaylist(picked);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void enqueuePlaylist(java.util.List<QueueItem> items) {
        int added = 0;
        for (QueueItem item : items) {
            try {
                QueueService.enqueue(this, item);
                added++;
            } catch (Throwable tr) {
                Diag.log(this, "playlist enqueue failed: " + tr.getClass().getSimpleName());
            }
        }
        Toast.makeText(this, getString(R.string.playlist_added, added), Toast.LENGTH_SHORT).show();
        selectTab(TAB_QUEUES);
    }

    @Override
    public void onBackPressed() {
        if (selecting) {
            exitSelection();
            return;
        }
        if (currentTab != TAB_DOWNLOADS) {
            selectTab(TAB_DOWNLOADS);
            return;
        }
        super.onBackPressed();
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
            selectTab(TAB_SETTINGS);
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
