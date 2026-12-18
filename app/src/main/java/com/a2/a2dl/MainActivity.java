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
    private View browserPanel;
    private View browserFrame;
    private android.widget.FrameLayout browserContainer;
    private View browserHome;
    private final java.util.List<String> browserFound = new java.util.ArrayList<>();
    private WebView browserWeb;
    private EditText browserAddress;
    private boolean browserStarted = false;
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
        browserPanel = findViewById(R.id.browser_panel);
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
        if (browserPanel != null) browserPanel.setVisibility(browse ? View.VISIBLE : View.GONE);
        if (panelQueues != null) panelQueues.setVisibility(queues ? View.VISIBLE : View.GONE);
        settingsPanel.setVisibility(settings ? View.VISIBLE : View.GONE);
        updateNavSelection();

        if (browse) {
            setupBrowser();
            return;
        }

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
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private void setupBrowser() {
        if (browserStarted) return;
        browserStarted = true;
        try {
            browserFrame = findViewById(R.id.browser_web_frame);
            browserContainer = (android.widget.FrameLayout) browserFrame;
            browserHome = findViewById(R.id.browser_home);
            browserAddress = findViewById(R.id.browser_address);
            if (browserFrame == null) return;

            browserWeb = new WebView(this);
            browserContainer.addView(browserWeb, new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT));

            android.webkit.WebSettings settings = browserWeb.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setSaveFormData(false);
            settings.setSavePassword(false);
            settings.setLoadWithOverviewMode(true);
            settings.setUseWideViewPort(true);

            android.webkit.CookieManager cookies = android.webkit.CookieManager.getInstance();
            cookies.setAcceptCookie(true);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                cookies.setAcceptThirdPartyCookies(browserWeb, true);
            }

            Blocking.load(this);
            browserWeb.setWebViewClient(new android.webkit.WebViewClient() {
                @Override
                public android.webkit.WebResourceResponse shouldInterceptRequest(
                        WebView view, android.webkit.WebResourceRequest request) {
                    try {
                        String url = request == null || request.getUrl() == null
                                ? null : request.getUrl().toString();
                        if (url == null) return null;
                        String host = android.net.Uri.parse(url).getHost();
                        if (host != null && !Blocking.isOffFor(MainActivity.this, url)) {
                            Blocking.Kind kind = Blocking.kindOf(MainActivity.this, host);
                            if (kind != null) {
                                Blocking.count(MainActivity.this, kind);
                                return new android.webkit.WebResourceResponse(
                                        "text/plain", "utf-8",
                                        new java.io.ByteArrayInputStream(new byte[0]));
                            }
                        }
                        collectMedia(url);
                    } catch (Throwable ignored) {
                    }
                    return null;
                }

                @Override
                public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
                    super.onPageStarted(view, url, icon);
                    if (browserAddress != null && url != null) browserAddress.setText(url);
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    if (browserAddress != null && url != null) browserAddress.setText(url);
                    if (url != null) {
                        BrowserStore.visited(MainActivity.this, view.getTitle(), url);
                        Tabs.updateActive(MainActivity.this, url, view.getTitle());
                        renderTabCount();
                    }
                    showBrowserHome(false);
                    renderBrowserHome();
                    updateBrowserBar();
                }
            });
            browserWeb.setWebChromeClient(new android.webkit.WebChromeClient() {
                @Override
                public void onReceivedTitle(WebView view, String title) {
                    super.onReceivedTitle(view, title);
                    if (browserAddress != null && view.getUrl() != null) {
                        browserAddress.setText(view.getUrl());
                    }
                    if (view.getUrl() != null && title != null && !title.trim().isEmpty()) {
                        Tabs.updateActive(MainActivity.this, view.getUrl(), title);
                        renderTabCount();
                    }
                }
            });
            browserWeb.setDownloadListener(new android.webkit.DownloadListener() {
                @Override
                public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                            String mimetype, long contentLength) {
                    Diag.log(MainActivity.this, "browser download request: " + Diag.link(url));
                    sendLinkToDownload(url);
                }
            });

            if (browserAddress != null) {
                browserAddress.setOnEditorActionListener(new TextView.OnEditorActionListener() {
                    @Override
                    public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                        openTypedAddress();
                        return true;
                    }
                });
            }
            wireBrowserButton(R.id.browser_go, new Runnable() {
                @Override
                public void run() {
                    openTypedAddress();
                }
            });
            wireBrowserButton(R.id.browser_back, new Runnable() {
                @Override
                public void run() {
                    if (browserWeb != null && browserWeb.canGoBack()) browserWeb.goBack();
                }
            });
            wireBrowserButton(R.id.browser_forward, new Runnable() {
                @Override
                public void run() {
                    if (browserWeb != null && browserWeb.canGoForward()) browserWeb.goForward();
                }
            });
            View tabsBtn = findViewById(R.id.browser_tabs_btn);
            if (tabsBtn != null) {
                tabsBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showTabs();
                    }
                });
            }
            renderTabCount();
            wireBrowserButton(R.id.browser_shield, new Runnable() {
                @Override
                public void run() {
                    showProtection();
                }
            });
            wireBrowserButton(R.id.browser_reload, new Runnable() {
                @Override
                public void run() {
                    if (browserWeb != null) browserWeb.reload();
                }
            });
            wireBrowserButton(R.id.browser_home_btn, new Runnable() {
                @Override
                public void run() {
                    showBrowserHome(true);
                }
            });
            wireBrowserButton(R.id.browser_media, new Runnable() {
                @Override
                public void run() {
                    showFoundMedia();
                }
            });
            wireBrowserButton(R.id.browser_menu, new Runnable() {
                @Override
                public void run() {
                    showBrowserMenu();
                }
            });
            wireBrowserButton(R.id.browser_download, new Runnable() {
                @Override
                public void run() {
                    downloadCurrentPage();
                }
            });
            wireBrowserButton(R.id.browser_add_shortcut, new Runnable() {
                @Override
                public void run() {
                    addCurrentAsShortcut();
                }
            });

            showBrowserHome(true);
            renderBrowserHome();
            Diag.log(this, "browser ready");
        } catch (Throwable tr) {
            CrashLog.write(this, "browser tab", tr);
            Toast.makeText(this, "المتصفح مشتغلش على الجهاز ده.", Toast.LENGTH_LONG).show();
        }
    }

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

    private void showBrowserHome(boolean home) {
        if (browserHome != null) browserHome.setVisibility(home ? View.VISIBLE : View.GONE);
        if (browserFrame != null) browserFrame.setVisibility(home ? View.GONE : View.VISIBLE);
        if (home && browserWeb != null) browserWeb.stopLoading();
        if (browserAddress != null && home) browserAddress.setText("");
        renderBrowserHome();
    }

    /** One tile on the browse home: the site's icon over its name, or the add tile. */
    private View shortcutTile(String label, final String url, View.OnClickListener action) {
        View tile = getLayoutInflater().inflate(R.layout.view_shortcut_tile,
                (android.view.ViewGroup) findViewById(R.id.browser_shortcuts), false);
        android.widget.GridLayout.LayoutParams params = new android.widget.GridLayout.LayoutParams(
                android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f),
                android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f));
        params.width = 0;
        params.setMargins(dp(4), dp(4), dp(4), dp(4));
        tile.setLayoutParams(params);
        android.widget.TextView name = tile.findViewById(R.id.tile_label);
        android.widget.ImageView icon = tile.findViewById(R.id.tile_icon);
        name.setText(label);
        if (url == null) {
            icon.setImageResource(R.drawable.ic_plus);
            icon.setImageTintList(android.content.res.ColorStateList.valueOf(
                    getColor(R.color.brand)));
            tile.setOnClickListener(action);
            return tile;
        }
        Favicons.load(this, url, icon);
        tile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadInBrowser(url);
            }
        });
        tile.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                BrowserStore.removeShortcut(MainActivity.this, url);
                renderBrowserHome();
                return true;
            }
        });
        return tile;
    }

    /** The one-line protection status under the visits. */
    private void renderProtectLine() {
        View protect = findViewById(R.id.browser_protect_line);
        if (!(protect instanceof TextView)) return;
        try {
            int[] counts = Blocking.today(this);
            ((TextView) protect).setText(getString(R.string.browser_blocked,
                    counts[0], counts[1], counts[2]));
        } catch (Throwable tr) {
            ((TextView) protect).setText("");
        }
    }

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
    private void renderTabCount() {
        try {
            View view = findViewById(R.id.browser_tabs_btn);
            if (!(view instanceof android.widget.TextView)) return;
            int count = Math.max(1, Tabs.count(this));
            ((android.widget.TextView) view).setText(String.valueOf(count));
        } catch (Throwable tr) {
            Diag.log(this, "tab count failed: " + tr.getClass().getSimpleName());
        }
    }

    private void showTabs() {
        try {
            final com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                    new com.google.android.material.bottomsheet.BottomSheetDialog(this);
            View view = getLayoutInflater().inflate(R.layout.sheet_tabs, null);
            sheet.setContentView(view);
            final android.widget.LinearLayout list = view.findViewById(R.id.tabs_list);
            final java.util.List<Tabs.Tab> tabs = Tabs.all(this);
            final int active = Tabs.active(this);
            if (tabs.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText(R.string.browser_tabs_empty);
                empty.setPadding(0, dp(12), 0, dp(12));
                list.addView(empty);
            }
            for (int i = 0; i < tabs.size(); i++) {
                final int index = i;
                final Tabs.Tab tab = tabs.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setBackgroundResource(R.drawable.row_card);
                row.setPadding(dp(12), dp(10), dp(8), dp(10));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                params.bottomMargin = dp(8);
                row.setLayoutParams(params);

                android.widget.ImageView icon = new android.widget.ImageView(this);
                icon.setLayoutParams(new LinearLayout.LayoutParams(dp(28), dp(28)));
                Favicons.load(this, tab.url, icon);
                row.addView(icon);

                LinearLayout text = new LinearLayout(this);
                text.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                textParams.setMarginStart(dp(10));
                text.setLayoutParams(textParams);

                TextView title = new TextView(this);
                title.setText(tab.title);
                title.setTextDirection(View.TEXT_DIRECTION_LOCALE);
                title.setMaxLines(1);
                title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                text.addView(title);

                TextView meta = new TextView(this);
                meta.setText(index == active
                        ? tab.host() + " · " + getString(R.string.protect_site_on)
                        : tab.host());
                meta.setMaxLines(1);
                meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
                meta.setTextSize(12f);
                meta.setTextColor(getColor(R.color.text_muted));
                text.addView(meta);
                row.addView(text);

                android.widget.ImageView close = new android.widget.ImageView(this);
                close.setImageResource(R.drawable.ic_close);
                close.setColorFilter(getColor(R.color.text_muted));
                close.setPadding(dp(8), dp(8), dp(8), dp(8));
                close.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Tabs.close(MainActivity.this, index);
                        sheet.dismiss();
                        showTabs();
                        renderTabCount();
                    }
                });
                row.addView(close);

                row.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Tabs.setActive(MainActivity.this, index);
                        if (browserWeb != null && !tab.url.isEmpty()) browserWeb.loadUrl(tab.url);
                        sheet.dismiss();
                        renderTabCount();
                    }
                });
                list.addView(row);
            }

            view.findViewById(R.id.tabs_close_all).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Tabs.closeAll(MainActivity.this);
                    sheet.dismiss();
                    renderTabCount();
                    if (browserWeb != null) browserWeb.loadUrl(BLANK_PAGE);
                }
            });
            view.findViewById(R.id.tabs_new).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Tabs.open(MainActivity.this, BLANK_PAGE,
                            getString(R.string.browser_tabs_new_tab));
                    sheet.dismiss();
                    renderTabCount();
                    if (browserWeb != null) browserWeb.loadUrl(BLANK_PAGE);
                }
            });
            sheet.show();
        } catch (Throwable tr) {
            Diag.log(this, "tabs sheet failed: " + tr.getClass().getSimpleName());
        }
    }

    private void renderBrowserHome() {
        try {
            BrowserStore.ensureDefaults(this);
            renderShortcutGrid();
            renderVisits();
            renderProtectLine();
        } catch (Throwable tr) {
            Diag.log(this, "browser home failed: " + tr.getClass().getSimpleName());
        }
    }

    /** Four tiles to a row, every one the same size, with «إضافة» last. */
    private void renderShortcutGrid() {
        android.widget.GridLayout grid = findViewById(R.id.browser_shortcuts);
        if (grid == null) return;
        grid.removeAllViews();
        java.util.List<BrowserStore.Entry> shortcuts = BrowserStore.shortcuts(this);
        for (final BrowserStore.Entry entry : shortcuts) {
            grid.addView(shortcutTile(entry.label(), entry.url, null));
        }
        grid.addView(shortcutTile(getString(R.string.browser_shortcut_add), null,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        addCurrentAsShortcut();
                    }
                }));
        View hint = findViewById(R.id.browser_shortcuts_empty);
        if (hint != null) hint.setVisibility(shortcuts.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /** Recent visits as cards: icon, title, domain, when, and how often. */
    private void renderVisits() {
        LinearLayout list = findViewById(R.id.browser_recent_list);
        if (list == null) return;
        list.removeAllViews();
        java.util.List<Visits.Row> rows = Visits.collapse(BrowserStore.recent(this));
        int cap = 10;
        long now = System.currentTimeMillis();
        for (int i = 0; i < Math.min(rows.size(), cap); i++) {
            list.addView(visitCard(rows.get(i), now));
        }
        if (rows.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.browser_visits_empty);
            empty.setTextSize(13f);
            empty.setTextColor(getColor(R.color.text_muted));
            empty.setPadding(0, dp(8), 0, dp(8));
            list.addView(empty);
        }
        View all = findViewById(R.id.browser_visits_all);
        if (all != null) {
            all.setVisibility(rows.size() > cap ? View.VISIBLE : View.GONE);
            all.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showHistory();
                }
            });
        }
        View clear = findViewById(R.id.browser_visits_clear);
        if (clear != null) {
            clear.setVisibility(rows.isEmpty() ? View.GONE : View.VISIBLE);
            clear.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    BrowserStore.clearHistory(MainActivity.this);
                    renderBrowserHome();
                }
            });
        }
    }

    private View visitCard(final Visits.Row row, long now) {
        View card = getLayoutInflater().inflate(R.layout.view_visit_row,
                (android.view.ViewGroup) findViewById(R.id.browser_recent_list), false);
        TextView title = card.findViewById(R.id.visit_title);
        TextView meta = card.findViewById(R.id.visit_meta);
        android.widget.ImageView icon = card.findViewById(R.id.visit_icon);
        title.setText(row.title.isEmpty() ? row.host() : row.title);
        StringBuilder line = new StringBuilder(row.host());
        String ago = Visits.ago(row.at, now);
        if (!ago.isEmpty()) line.append(" · ").append(ago);
        String count = Visits.visits(row.count);
        if (!count.isEmpty()) line.append(" · ").append(count);
        meta.setText(line.toString());
        Favicons.load(this, row.url, icon);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadInBrowser(row.url);
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                BrowserStore.forget(MainActivity.this, row.url);
                renderBrowserHome();
                return true;
            }
        });
        return card;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void loadInBrowser(String url) {
        if (browserWeb == null || url == null || url.isEmpty()) return;
        showBrowserHome(false);
        browserWeb.loadUrl(url);
        if (browserAddress != null) browserAddress.setText(url);
        updateBrowserBar();
    }

    private void updateBrowserBar() {
        View back = findViewById(R.id.browser_back);
        if (back != null) back.setEnabled(browserWeb != null && browserWeb.canGoBack());
        View forward = findViewById(R.id.browser_forward);
        if (forward != null) forward.setEnabled(browserWeb != null && browserWeb.canGoForward());
    }

    private void openTypedAddress() {
        try {
            String typed = browserAddress == null || browserAddress.getText() == null
                    ? "" : browserAddress.getText().toString().trim();
            if (typed.isEmpty()) return;
            loadInBrowser(addressOf(typed));
        } catch (Throwable tr) {
            Diag.log(this, "browser address failed: " + tr.getClass().getSimpleName());
        }
    }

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

    /** Media requests the page makes: what the download sheet can be offered for. */
    /** Keeps the media button showing how many items the page has given us. */
    private void refreshMediaButton() {
        try {
            View media = findViewById(R.id.browser_media);
            if (media instanceof TextView) {
                ((TextView) media).setText(browserFound.isEmpty()
                        ? "" : String.valueOf(browserFound.size()));
            }
        } catch (Throwable ignored) {
        }
    }

    private void collectMedia(String url) {
        String lower = url.toLowerCase(java.util.Locale.US);
        boolean media = lower.contains(".m3u8") || lower.contains(".mpd")
                || lower.endsWith(".mp4") || lower.contains(".mp4?")
                || lower.endsWith(".webm") || lower.endsWith(".mkv")
                || lower.endsWith(".mp3") || lower.endsWith(".m4a")
                || lower.endsWith(".flac") || lower.endsWith(".opus") || lower.endsWith(".ogg");
        if (!media) return;
        synchronized (browserFound) {
            if (browserFound.size() >= 60 || browserFound.contains(url)) return;
            browserFound.add(url);
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                refreshMediaButton();
            }
        });
    }

    private void showFoundMedia() {
        final String page = currentPageUrl();
        // YouTube and the other engine-handled sites never expose a direct media request, so
        // sniffing cannot find anything there: hand the page URL to the engine instead.
        if (EngineHosts.isHandled(page)) {
            Diag.log(this, "media: engine-handled page, going to the download sheet");
            Toast.makeText(this, R.string.browser_media_engine_hint, Toast.LENGTH_SHORT).show();
            sendLinkToDownload(page);
            return;
        }
        final java.util.List<String> found;
        synchronized (browserFound) {
            found = new java.util.ArrayList<>(browserFound);
        }
        if (found.isEmpty()) {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(R.string.browser_no_media_title)
                    .setMessage(R.string.browser_no_media)
                    .setPositiveButton(R.string.browser_download, new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface dialog, int which) {
                            downloadCurrentPage();
                        }
                    })
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
            return;
        }
        final String[] labels = new String[found.size() + 1];
        for (int i = 0; i < found.size(); i++) {
            String url = found.get(i);
            String host = Cookies.hostOf(url);
            String path = url.contains("?") ? url.substring(0, url.indexOf('?')) : url;
            int slash = path.lastIndexOf('/');
            String file = slash >= 0 ? path.substring(slash + 1) : path;
            labels[i] = (host == null ? "" : host) + " · " + file;
        }
        labels[found.size()] = getString(R.string.browser_media_page_row);
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(getString(R.string.browser_media_found, found.size()))
                .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        if (which >= found.size()) {
                            downloadCurrentPage();
                            return;
                        }
                        sendLinkToDownload(found.get(which));
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showBrowserMenu() {
        final String[] items = new String[]{
                getString(R.string.browser_menu_bookmark),
                getString(R.string.browser_menu_bookmarks),
                getString(R.string.browser_menu_history),
                getString(R.string.browser_menu_signins),
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P
                        ? getString(R.string.browser_private_open)
                        : getString(R.string.private_unavailable),
                getString(R.string.browser_menu_protection)
        };
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.browser_menu)
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        if (which == 0) toggleBookmarkHere();
                        else if (which == 1) showBookmarks();
                        else if (which == 2) showHistory();
                        else if (which == 3) showSignIns();
                        else if (which == 4) openPrivateBrowser();
                        else showProtection();
                    }
                })
                .show();
    }

    private String currentPageUrl() {
        if (browserWeb == null) return "";
        String url = browserWeb.getUrl();
        return url == null ? "" : url;
    }

    private void toggleBookmarkHere() {
        String url = currentPageUrl();
        if (url.isEmpty()) {
            Toast.makeText(this, R.string.browser_need_page, Toast.LENGTH_SHORT).show();
            return;
        }
        boolean had = BrowserStore.isBookmarked(this, url);
        BrowserStore.toggleBookmark(this, browserWeb.getTitle(), url);
        Toast.makeText(this, had ? R.string.browser_bookmark_removed : R.string.browser_bookmark_added,
                Toast.LENGTH_SHORT).show();
    }

    private void addCurrentAsShortcut() {
        String url = currentPageUrl();
        if (url.isEmpty()) {
            Toast.makeText(this, R.string.browser_need_page, Toast.LENGTH_SHORT).show();
            return;
        }
        BrowserStore.addShortcut(this, browserWeb.getTitle(), url);
        Toast.makeText(this, R.string.browser_shortcut_added, Toast.LENGTH_SHORT).show();
        renderBrowserHome();
    }

    private void showBookmarks() {
        final java.util.List<BrowserStore.Entry> entries = BrowserStore.bookmarks(this);
        if (entries.isEmpty()) {
            Toast.makeText(this, R.string.browser_no_bookmarks, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) labels[i] = entries.get(i).label();
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.browser_menu_bookmarks)
                .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        loadInBrowser(entries.get(which).url);
                    }
                })
                .setNeutralButton(R.string.browser_clear, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        BrowserStore.clearHistory(MainActivity.this);
                    }
                })
                .show();
    }

    private void showHistory() {
        final java.util.List<BrowserStore.Entry> entries = BrowserStore.history(this);
        if (entries.isEmpty()) {
            Toast.makeText(this, R.string.browser_no_recent, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[Math.min(entries.size(), 50)];
        for (int i = 0; i < labels.length; i++) labels[i] = entries.get(i).label();
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.browser_menu_history)
                .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        loadInBrowser(entries.get(which).url);
                    }
                })
                .setNeutralButton(R.string.browser_clear, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        BrowserStore.clearHistory(MainActivity.this);
                        renderBrowserHome();
                    }
                })
                .show();
    }

    private void showSignIns() {
        final java.util.List<String> sites = Cookies.domains(this);
        if (sites.isEmpty()) {
            Toast.makeText(this, R.string.browser_no_signins, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = sites.toArray(new String[0]);
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.browser_menu_signins)
                .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        String site = sites.get(which);
                        Cookies.removeSite(MainActivity.this, site);
                        try {
                            android.webkit.CookieManager.getInstance().flush();
                        } catch (Throwable ignored) {
                        }
                        refreshCookies();
                        Toast.makeText(MainActivity.this,
                                getString(R.string.browser_signed_out, site), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton(R.string.cookies_clear, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        Cookies.clear(MainActivity.this);
                        refreshCookies();
                    }
                })
                .show();
    }

    /**
     * Private browsing runs in its own process with its own WebView data directory. That
     * separation needs API 28; below it the two would share one cookie store, so it is not
     * offered there at all rather than offered with a promise it cannot keep.
     */
    private void openPrivateBrowser() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) {
            Toast.makeText(this, R.string.private_needs_newer, Toast.LENGTH_LONG).show();
            return;
        }
        try {
            PrivateBrowserActivity.open(this);
        } catch (Throwable tr) {
            Diag.log(this, "private browser failed: " + tr.getClass().getSimpleName());
        }
    }

    private void showProtection() {
        try {
            final com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                    new com.google.android.material.bottomsheet.BottomSheetDialog(this);
            View view = getLayoutInflater().inflate(R.layout.sheet_protection, null);
            sheet.setContentView(view);
            final String url = currentPageUrl();
            final String site = Cookies.siteOf(url);

            TextView siteView = view.findViewById(R.id.protect_site);
            siteView.setText(site == null ? getString(R.string.browser_need_page) : site);

            final TextView status = view.findViewById(R.id.protect_status);
            final TextView siteState = view.findViewById(R.id.protect_site_state);
            final TextView updateState = view.findViewById(R.id.protect_update_state);
            final android.widget.ProgressBar spinner =
                    view.findViewById(R.id.protect_update_spinner);
            final android.widget.CompoundButton adsSwitch =
                    view.findViewById(R.id.protect_switch_ads);
            final android.widget.CompoundButton trackersSwitch =
                    view.findViewById(R.id.protect_switch_trackers);
            final android.widget.CompoundButton malwareSwitch =
                    view.findViewById(R.id.protect_switch_malware);
            final android.widget.CompoundButton siteSwitch =
                    view.findViewById(R.id.protect_switch_site);

            status.setText(statusLine(site));

            adsSwitch.setChecked(Blocking.isOn(this, Blocking.Kind.ADS));
            trackersSwitch.setChecked(Blocking.isOn(this, Blocking.Kind.TRACKERS));
            malwareSwitch.setChecked(Blocking.isOn(this, Blocking.Kind.MALWARE));

            bindProtectSwitch(adsSwitch, Blocking.Kind.ADS, sheet);
            bindProtectSwitch(trackersSwitch, Blocking.Kind.TRACKERS, sheet);
            bindProtectSwitch(malwareSwitch, Blocking.Kind.MALWARE, sheet);

            siteSwitch.setEnabled(site != null);
            siteSwitch.setChecked(site != null && !Blocking.isOffFor(this, url));
            if (site == null) {
                view.findViewById(R.id.protect_row_site).setVisibility(View.GONE);
            } else {
                siteState.setText(siteSwitch.isChecked()
                        ? R.string.protect_site_on : R.string.protect_site_off);
            }
            siteSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(android.widget.CompoundButton button, boolean checked) {
                    if (site == null) return;
                    Blocking.setOffFor(MainActivity.this, currentPageUrl(), !checked);
                    siteState.setText(checked ? R.string.protect_site_on : R.string.protect_site_off);
                    if (browserWeb != null) browserWeb.reload();
                    renderBrowserHome();
                }
            });

            showListState(updateState);
            view.findViewById(R.id.protect_row_update).setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            updateState.setText(R.string.protect_update_running);
                            spinner.setVisibility(View.VISIBLE);
                            new Thread(new Runnable() {
                                @Override
                                public void run() {
                                    final ListUpdater.Result result = ListUpdater.refresh(MainActivity.this);
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            spinner.setVisibility(View.GONE);
                                            if (result.ok) {
                                                updateState.setText(String.format(
                                                        java.util.Locale.US,
                                                        getResources().getString(
                                                                R.string.protect_update_ok),
                                                        totalEntries()));
                                            } else {
                                                updateState.setText(getString(
                                                        R.string.protect_update_failed,
                                                        result.error == null ? "" : result.error));
                                            }
                                            status.setText(statusLine(Cookies.siteOf(
                                                    currentPageUrl())));
                                            renderBrowserHome();
                                        }
                                    });
                                }
                            }, "list-update-now").start();
                        }
                    });

            sheet.show();
        } catch (Throwable tr) {
            Diag.log(this, "protection sheet failed: " + tr.getClass().getSimpleName());
        }
    }

    private void bindProtectSwitch(android.widget.CompoundButton view,
                                   final Blocking.Kind kind,
                                   final com.google.android.material.bottomsheet.BottomSheetDialog sheet) {
        view.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton button, boolean checked) {
                Blocking.setOn(MainActivity.this, kind, checked);
                if (browserWeb != null) browserWeb.reload();
                renderBrowserHome();
            }
        });
    }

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
    private void sendLinkToDownload(String url) {
        sendLinkToDownload(url, false);
    }

    private void sendLinkToDownload(String url, boolean skipPlaylistOffer) {
        if (url == null || url.trim().isEmpty()) {
            Toast.makeText(this, R.string.browser_need_page, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            android.webkit.CookieManager manager = android.webkit.CookieManager.getInstance();
            String pageCookies = manager.getCookie(url);
            String origin = Cookies.originOf(url);
            String rootCookies = origin == null || origin.equals(url)
                    ? null : manager.getCookie(origin);
            if (Cookies.mergeFromHeader(this, url, pageCookies, rootCookies)) {
                manager.flush();
                Cookies.saveUserAgent(this, url, browserWeb == null
                        ? "" : browserWeb.getSettings().getUserAgentString());
                refreshCookies();
            }
        } catch (Throwable tr) {
            Diag.log(this, "browser cookies failed: " + tr.getClass().getSimpleName());
        }
        if (!skipPlaylistOffer && Playlists.isPlaylist(url)) {
            offerPlaylist(url);
            return;
        }
        FormatSheetActivity.open(this, url);
    }

    /** A playlist link: the whole list, a pick from it, or just the one video. */
    private void offerPlaylist(final String url) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.playlist_title)
                .setMessage(R.string.playlist_message)
                .setPositiveButton(R.string.playlist_all, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        probePlaylist(url, true);
                    }
                })
                .setNeutralButton(R.string.playlist_pick, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        probePlaylist(url, false);
                    }
                })
                .setNegativeButton(R.string.playlist_single, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        sendLinkToDownload(url, true);
                    }
                })
                .show();
    }

    private void probePlaylist(final String url, final boolean all) {
        Toast.makeText(this, R.string.playlist_reading, Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                java.util.List<QueueItem> found = null;
                String failure = null;
                try {
                    Engine.awaitReady(240);
                    found = Engine.playlistEntries(MainActivity.this, url);
                } catch (Throwable tr) {
                    failure = tr.getClass().getSimpleName();
                    Diag.log(MainActivity.this, "playlist read failed: " + failure);
                }
                final java.util.List<QueueItem> entries = found;
                final String error = failure;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (entries == null || entries.isEmpty()) {
                            Toast.makeText(MainActivity.this,
                                    error == null ? R.string.playlist_empty : R.string.playlist_failed,
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (all) enqueuePlaylist(entries);
                        else showPlaylistPicker(entries);
                    }
                });
            }
        }, "a2dl-playlist").start();
    }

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

    private void downloadCurrentPage() {
        sendLinkToDownload(currentPageUrl());
    }

    @Override
    public void onBackPressed() {
        if (selecting) {
            exitSelection();
            return;
        }
        if (currentTab == TAB_BROWSE && browserWeb != null && browserWeb.canGoBack()
                && browserFrame != null && browserFrame.getVisibility() == View.VISIBLE) {
            browserWeb.goBack();
            return;
        }
        if (currentTab == TAB_BROWSE && browserHome != null
                && browserHome.getVisibility() != View.VISIBLE) {
            showBrowserHome(true);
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
