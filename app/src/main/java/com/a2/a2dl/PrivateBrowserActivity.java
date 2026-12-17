package com.a2.a2dl;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebViewDatabase;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

/**
 * The private browser. It runs in its own process (android:process=":private") with its own
 * WebView data directory, so it starts with no cookies from the normal session, cannot read
 * them and cannot write to them. Everything it keeps is wiped when it closes.
 *
 * <p>Nothing here is written to the app's history, its shortcuts or its cookies.txt. A download
 * started from here is saved to Downloads/2A DL like any other, with its own name, and the sheet
 * says so before it starts.
 */
public class PrivateBrowserActivity extends AppCompatActivity {

    private static final String SUFFIX = "private";

    private WebView web;
    private EditText address;
    private boolean suffixSet = false;

    public static void open(android.content.Context context) {
        context.startActivity(new android.content.Intent(context, PrivateBrowserActivity.class));
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            // Must happen before the first WebView in this process exists.
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P && !suffixSet) {
                WebView.setDataDirectorySuffix(SUFFIX);
                suffixSet = true;
            }
            setContentView(R.layout.activity_private);

            web = findViewById(R.id.private_web);
            address = findViewById(R.id.private_address);

            WebSettings settings = web.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setSaveFormData(false);
            settings.setSavePassword(false);
            settings.setLoadWithOverviewMode(true);
            settings.setUseWideViewPort(true);

            CookieManager cookies = CookieManager.getInstance();
            cookies.setAcceptCookie(true);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                cookies.setAcceptThirdPartyCookies(web, true);
            }

            web.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    if (address != null && url != null) address.setText(url);
                }
            });

            address.setOnEditorActionListener(new TextView.OnEditorActionListener() {
                @Override
                public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                    go();
                    return true;
                }
            });
            findViewById(R.id.private_go).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    go();
                }
            });
            findViewById(R.id.private_back).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (web.canGoBack()) web.goBack();
                }
            });
            findViewById(R.id.private_download).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    offerDownload();
                }
            });
            findViewById(R.id.private_close).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });

            web.loadUrl("https://www.google.com/");
            Diag.log(this, "private browser opened");
        } catch (Throwable tr) {
            CrashLog.write(this, "private browser", tr);
            Toast.makeText(this, "المتصفح الخاص مشتغلش على الجهاز ده.", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void go() {
        try {
            String typed = address.getText() == null ? "" : address.getText().toString().trim();
            if (typed.isEmpty()) return;
            web.loadUrl(MainActivity.addressOf(typed));
        } catch (Throwable ignored) {
        }
    }

    /** Says plainly what this download saves, then hands the link to the normal sheet. */
    private void offerDownload() {
        final String url = web.getUrl();
        if (url == null || url.isEmpty()) {
            Toast.makeText(this, R.string.browser_need_page, Toast.LENGTH_SHORT).show();
            return;
        }
        Diag.log(this, "private download: " + Diag.link(url));
        new AlertDialog.Builder(this)
                .setTitle(R.string.private_download_title)
                .setMessage(R.string.private_download_body)
                .setPositiveButton(R.string.private_download_go, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        // No cookies are saved and no history is written for this page.
                        FormatSheetActivity.open(PrivateBrowserActivity.this, url);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        wipe();
        try {
            if (web != null) {
                web.stopLoading();
                web.destroy();
            }
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    /** Leaves nothing behind: no cookies, no site storage, no cache, no form data. */
    private void wipe() {
        try {
            CookieManager cookies = CookieManager.getInstance();
            cookies.removeAllCookies(null);
            cookies.flush();
            WebStorage.getInstance().deleteAllData();
            WebViewDatabase.getInstance(this).clearFormData();
            WebViewDatabase.getInstance(this).clearHttpAuthUsernamePassword();
            if (web != null) {
                web.clearCache(true);
                web.clearFormData();
                web.clearHistory();
            }
            Diag.log(this, "private browser wiped");
        } catch (Throwable tr) {
            Diag.log(this, "private wipe failed: " + tr.getClass().getSimpleName());
        }
    }
}
