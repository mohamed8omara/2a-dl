package com.a2.a2dl;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.ByteArrayInputStream;
import java.util.List;

/**
 * The browser screen: its own window, its own header, its own toolbar.
 *
 * <p>Opening it starts on the home content — the shortcut grid and the recent visits — and any
 * address, shortcut or history row loads a page in place. The header carries the tab counter and
 * the address pill; the toolbar carries shield, reload, home, back and forward, in the order the
 * reference shows, with the shield green while protection is on.
 */
public class BrowserActivity extends AppCompatActivity {

    private WebView web;
    private EditText address;
    private ImageView lock;
    private ScrollView homeScroll;
    private LinearLayout homeColumn;
    private boolean onHome = true;
    /** Media requests the page made: what the download pill is offered for. */
    private final java.util.List<String> found = new java.util.ArrayList<>();

    public static void open(Context context) {
        context.startActivity(new Intent(context, BrowserActivity.class));
    }

    public static void open(Context context, String url) {
        Intent intent = new Intent(context, BrowserActivity.class);
        intent.putExtra("url", url);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_browser);
        address = findViewById(R.id.browser_url);
        lock = findViewById(R.id.browser_lock);
        homeScroll = findViewById(R.id.browser_home_scroll);
        homeColumn = findViewById(R.id.browser_home_column);

        Blocking.load(this);
        setupWeb();
        setupHeader();
        setupToolbar();
        setupDownloadPill();
        renderHome();
        renderTabCount();
        setupTabsButton();

        String url = getIntent().getStringExtra("url");
        if (url != null && !url.isEmpty()) load(url);
    }

    @Override
    public void onResume() {
        super.onResume();
        renderTabCount();
        if (onHome) renderHome();
    }

    @Override
    public void onBackPressed() {
        if (!onHome && web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        if (!onHome) {
            showHome();
            return;
        }
        super.onBackPressed();
    }

    private void setupWeb() {
        FrameLayout frame = findViewById(R.id.browser_page_frame);
        web = new WebView(this);
        web.setVisibility(View.GONE);
        frame.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setSaveFormData(false);
        settings.setSavePassword(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                try {
                    String url = request == null || request.getUrl() == null
                            ? null : request.getUrl().toString();
                    if (url == null) return null;
                    String host = android.net.Uri.parse(url).getHost();
                    if (host != null && !Blocking.isOffFor(BrowserActivity.this, url)) {
                        Blocking.Kind kind = Blocking.kindOf(BrowserActivity.this, host);
                        if (kind != null) {
                            Blocking.count(BrowserActivity.this, kind);
                            return new WebResourceResponse("text/plain", "utf-8",
                                    new ByteArrayInputStream(new byte[0]));
                        }
                    }
                    collectMedia(url);
                } catch (Throwable ignored) {
                }
                return null;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap icon) {
                super.onPageStarted(view, url, icon);
                if (url != null) {
                    address.setText(displayUrl(url));
                    address.setGravity(android.view.Gravity.LEFT);
                    address.post(new Runnable() {
                        @Override
                        public void run() {
                            address.setSelection(0);
                        }
                    });
                    renderLock(url);
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (url != null) {
                    address.setText(displayUrl(url));
                    address.setGravity(android.view.Gravity.LEFT);
                    address.post(new Runnable() {
                        @Override
                        public void run() {
                            address.setSelection(0);
                        }
                    });
                    renderLock(url);
                    BrowserStore.visited(BrowserActivity.this, view.getTitle(), url);
                    Tabs.updateActive(BrowserActivity.this, url, view.getTitle());
                    renderTabCount();
                }
                updateBar();
            }
        });

        web.setDownloadListener(new android.webkit.DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                        String mimeType, long contentLength) {
                try {
                    String cookies = CookieManager.getInstance().getCookie(url);
                    FormatSheetActivity.open(BrowserActivity.this, url);
                    Diag.log(BrowserActivity.this, "browser download: "
                            + (cookies == null ? "no cookies" : "cookies kept"));
                } catch (Throwable tr) {
                    Diag.log(BrowserActivity.this, "download handoff failed: "
                            + tr.getClass().getSimpleName());
                }
            }
        });
    }

    /** The address reads as text until it is tapped: a long URL shows its head, not its tail. */
    private void editAddress() {
        address.setFocusable(true);
        address.setFocusableInTouchMode(true);
        address.setCursorVisible(true);
        address.requestFocus();
        address.setSelection(0, address.getText().length());
        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager)
                        getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.showSoftInput(address, 0);
    }

    private void lockAddress() {
        address.setFocusable(false);
        address.setFocusableInTouchMode(false);
        address.setCursorVisible(false);
        address.clearFocus();
        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager)
                        getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(address.getWindowToken(), 0);
    }

    private void setupHeader() {
        address.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editAddress();
            }
        });
        address.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView view, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    String typed = address.getText() == null
                            ? "" : address.getText().toString().trim();
                    if (!typed.isEmpty()) load(addressOf(typed));
                    return true;
                }
                return false;
            }
        });
        findViewById(R.id.browser_star).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String url = currentUrl();
                if (url.isEmpty()) {
                    Toast.makeText(BrowserActivity.this, R.string.browser_need_page,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                BrowserStore.addShortcut(BrowserActivity.this,
                        web == null ? null : web.getTitle(), url);
                Toast.makeText(BrowserActivity.this, R.string.browser_shortcut_added,
                        Toast.LENGTH_SHORT).show();
                renderStar();
            }
        });
    }

    private void setupToolbar() {
        findViewById(R.id.browser_shield).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ProtectionSheet.show(BrowserActivity.this, currentUrl(),
                        new ProtectionSheet.OnChanged() {
                            @Override
                            public void onChanged() {
                                if (web != null) web.reload();
                                if (onHome) renderHome();
                            }
                        });
            }
        });
        findViewById(R.id.browser_reload).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (onHome) {
                    renderHome();
                } else if (web != null) {
                    web.reload();
                }
            }
        });
        findViewById(R.id.browser_home).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showHome();
            }
        });
        findViewById(R.id.browser_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!onHome && web != null && web.canGoBack()) web.goBack();
            }
        });
        findViewById(R.id.browser_forward).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!onHome && web != null && web.canGoForward()) web.goForward();
            }
        });
    }

    /** The counter is a button: it opens the tabs sheet. */
    private void setupTabsButton() {
        View counter = findViewById(R.id.browser_tab_count);
        if (counter == null) return;
        counter.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TabsSheet.show(BrowserActivity.this, new TabsSheet.Host() {
                    @Override
                    public void onOpen(String url) {
                        if (url == null || url.isEmpty()) {
                            showHome();
                        } else {
                            load(url);
                        }
                        renderTabCount();
                    }

                    @Override
                    public void onNewTab() {
                        Tabs.open(BrowserActivity.this, "", getString(R.string.browser_tabs_new_tab));
                        showHome();
                        renderTabCount();
                    }

                    @Override
                    public void onCloseAll() {
                        renderTabCount();
                    }
                });
            }
        });
    }

    private void setupDownloadPill() {
        View pill = findViewById(R.id.browser_download_pill);
        if (pill == null) return;
        pill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                downloadPage();
            }
        });
        pill.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                showFound();
                return true;
            }
        });
    }

    private void renderHome() {
        BrowserHome.render(this, homeColumn, new BrowserHome.Host() {
            @Override
            public void onOpen(String url) {
                load(url);
            }

            @Override
            public void onAddShortcut() {
                String url = currentUrl();
                if (url.isEmpty()) {
                    Toast.makeText(BrowserActivity.this, R.string.browser_need_page,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                BrowserStore.addShortcut(BrowserActivity.this,
                        web == null ? null : web.getTitle(), url);
                renderHome();
            }

            @Override
            public void onAllVisits() {
                showHistory();
            }

            @Override
            public void onClearVisits() {
                BrowserStore.clearHistory(BrowserActivity.this);
                renderHome();
            }

            @Override
            public void onForget(String url) {
                BrowserStore.forget(BrowserActivity.this, url);
                renderHome();
            }
        });
    }

    /** The star is an outline until this page is saved, then filled in the accent colour. */
    /** What the pill shows: the address without the scheme and «www.», the way browsers do it. */
    private String displayUrl(String url) {
        if (url == null) return "";
        String value = url;
        if (value.startsWith("https://")) value = value.substring(8);
        else if (value.startsWith("http://")) value = value.substring(7);
        if (value.startsWith("www.")) value = value.substring(4);
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        return value;
    }

    private void renderStar() {
        View star = findViewById(R.id.browser_star);
        if (!(star instanceof ImageView)) return;
        String url = currentUrl();
        boolean saved = false;
        if (!url.isEmpty()) {
            for (BrowserStore.Entry entry : BrowserStore.shortcuts(this)) {
                if (BrowserStore.sameUrl(entry.url, url)) {
                    saved = true;
                    break;
                }
            }
        }
        ((ImageView) star).setImageResource(saved
                ? R.drawable.ic_star : R.drawable.ic_star_outline);
        ((ImageView) star).setImageTintList(android.content.res.ColorStateList.valueOf(
                getColor(saved ? R.color.brand : R.color.text)));
    }

    private void renderTabCount() {
        TextView counter = findViewById(R.id.browser_tab_count);
        if (counter != null) counter.setText(String.valueOf(Math.max(1, Tabs.count(this))));
    }

    private void showHome() {
        onHome = true;
        if (web != null) web.setVisibility(View.GONE);
        if (homeScroll != null) homeScroll.setVisibility(View.VISIBLE);
        address.setText("");
        address.setGravity(android.view.Gravity.START);
        lockAddress();
        renderHome();
        updateBar();
        renderStar();
        updateDownloadPill();
    }

    private void load(String url) {
        if (url == null || url.isEmpty()) return;
        onHome = false;
        if (homeScroll != null) homeScroll.setVisibility(View.GONE);
        if (web != null) {
            web.setVisibility(View.VISIBLE);
            web.loadUrl(url);
        }
        address.setText(displayUrl(url));
        address.setSelection(0);
        address.setGravity(android.view.Gravity.LEFT | android.view.Gravity.CENTER_VERTICAL);
        lockAddress();
                    address.post(new Runnable() {
                        @Override
                        public void run() {
                            address.setSelection(0);
                        }
                    });
        renderLock(url);
        Tabs.open(this, url, Cookies.hostOf(url));
        renderTabCount();
        updateBar();
        renderStar();
        updateDownloadPill();
    }

    private void updateBar() {
        View back = findViewById(R.id.browser_back);
        if (back != null) back.setEnabled(!onHome && web != null && web.canGoBack());
        View forward = findViewById(R.id.browser_forward);
        if (forward != null) forward.setEnabled(!onHome && web != null && web.canGoForward());
        View shield = findViewById(R.id.browser_shield);
        if (shield instanceof com.google.android.material.button.MaterialButton) {
            int tint = Blocking.isOn(this, Blocking.Kind.ADS)
                    || Blocking.isOn(this, Blocking.Kind.TRACKERS)
                    || Blocking.isOn(this, Blocking.Kind.MALWARE)
                    ? R.color.ok : R.color.text_muted;
            ((com.google.android.material.button.MaterialButton) shield).setIconTint(
                    android.content.res.ColorStateList.valueOf(getColor(tint)));
        }
    }

    private void renderLock(String url) {
        if (lock == null) return;
        boolean secure = url != null && url.startsWith("https://");
        lock.setImageTintList(android.content.res.ColorStateList.valueOf(
                getColor(secure ? R.color.ok : R.color.text_muted)));
        lock.setAlpha(secure ? 1f : 0.35f);
    }

    /** A request the page made that looks like playable media. */
    private void collectMedia(String url) {
        if (url == null) return;
        String lower = url.toLowerCase(java.util.Locale.US);
        boolean media = lower.contains(".m3u8") || lower.contains(".mpd")
                || lower.contains(".mp4") || lower.contains(".webm") || lower.contains(".mkv")
                || lower.contains(".mp3") || lower.contains(".m4a") || lower.contains(".flac")
                || lower.contains(".opus") || lower.contains(".ogg");
        if (!media) return;
        synchronized (found) {
            if (found.size() >= 60 || found.contains(url)) return;
            found.add(url);
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                updateDownloadPill();
            }
        });
    }

    /** The pill exists only when there is something to download on this page. */
    private void updateDownloadPill() {
        View pill = findViewById(R.id.browser_download_pill);
        if (pill == null) return;
        int count;
        synchronized (found) {
            count = found.size();
        }
        boolean engine = !onHome && EngineHosts.isHandled(currentUrl());
        boolean show = !onHome && (engine || count > 0);
        pill.setVisibility(show ? View.VISIBLE : View.GONE);
        TextView text = findViewById(R.id.browser_download_text);
        if (text != null) {
            text.setText(count > 0
                    ? getString(R.string.browser_download) + " · " + count
                    : getString(R.string.browser_download));
        }
    }

    /** Hands the page to the same format sheet the old panel opened, cookies and all. */
    private void downloadPage() {
        final String page = currentUrl();
        if (page.isEmpty()) {
            Toast.makeText(this, R.string.browser_need_page, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            CookieManager manager = CookieManager.getInstance();
            String pageCookies = manager.getCookie(page);
            String origin = Cookies.originOf(page);
            String rootCookies = origin == null || origin.equals(page) ? null : manager.getCookie(origin);
            if (Cookies.mergeFromHeader(this, page, pageCookies, rootCookies)) {
                manager.flush();
                Cookies.saveUserAgent(this, page, web == null
                        ? "" : web.getSettings().getUserAgentString());
            }
        } catch (Throwable tr) {
            Diag.log(this, "browser cookies failed: " + tr.getClass().getSimpleName());
        }
        FormatSheetActivity.open(this, page);
    }

    /** Long-press: what was actually detected, so the count is not a mystery. */
    private void showFound() {
        java.util.List<String> copy;
        synchronized (found) {
            copy = new java.util.ArrayList<>(found);
        }
        String page = currentUrl();
        if (copy.isEmpty()) {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(R.string.browser_no_media_title)
                    .setMessage(R.string.browser_no_media)
                    .setPositiveButton(R.string.action_cancel, null)
                    .show();
            return;
        }
        final String[] items = copy.toArray(new String[0]);
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.browser_no_media_title)
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        FormatSheetActivity.open(BrowserActivity.this, items[which]);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
        Diag.log(this, "media on " + Cookies.hostOf(page) + ": " + copy.size());
    }

    private String currentUrl() {
        if (onHome || web == null || web.getUrl() == null) return "";
        return web.getUrl();
    }

    private String addressOf(String typed) {
        String value = typed.trim();
        if (value.contains("://")) return value;
        if (value.contains(" ") || !value.contains(".")) {
            return "https://www.google.com/search?q=" + android.net.Uri.encode(value);
        }
        return "https://" + value;
    }

    /** The full history, from «كل الزيارات». */
    private void showHistory() {
        List<BrowserStore.Entry> entries = BrowserStore.history(this);
        String[] titles = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            titles[i] = entries.get(i).title.isEmpty()
                    ? entries.get(i).url : entries.get(i).title;
        }
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.browser_visits_all)
                .setItems(titles, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        load(BrowserStore.history(BrowserActivity.this).get(which).url);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }
}
