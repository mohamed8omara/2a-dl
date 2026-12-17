package com.a2.a2dl;

import android.annotation.SuppressLint;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

/**
 * In-app browser used to sign in to a site. Only the cookies are kept; no passwords are stored.
 *
 * <p>Note: the WebView cookie API only exposes the cookies a page's JavaScript can see, so
 * HttpOnly session cookies are not included. For sites that need those, the cookies.txt
 * import from a desktop browser stays the reliable path.
 */
public class LoginWebViewActivity extends AppCompatActivity {

    public static final String EXTRA_URL = "url";

    private WebView webView;
    private EditText urlField;
    private TextView status;
    private ProgressBar progress;
    private String currentUrl = "";

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_login);

            webView = findViewById(R.id.web_view);
            urlField = findViewById(R.id.url_field);
            status = findViewById(R.id.login_status);
            progress = findViewById(R.id.login_progress);

            WebSettings settings = webView.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setSaveFormData(false);
            settings.setSavePassword(false);
            settings.setUserAgentString(settings.getUserAgentString());

            CookieManager cookieManager = CookieManager.getInstance();
            cookieManager.setAcceptCookie(true);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                cookieManager.setAcceptThirdPartyCookies(webView, true);
            }

            webView.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    currentUrl = url;
                    urlField.setText(url);
                    progress.setVisibility(View.GONE);
                    updateStatus();
                }
            });
            webView.setWebChromeClient(new WebChromeClient() {
                @Override
                public void onProgressChanged(WebView view, int newProgress) {
                    progress.setVisibility(View.VISIBLE);
                    progress.setProgress(newProgress);
                }
            });

            findViewById(R.id.btn_go).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openTypedUrl();
                }
            });
            findViewById(R.id.btn_save).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    saveCookies();
                }
            });
            findViewById(R.id.btn_close).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });

            String start = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_URL);
            if (start == null || start.trim().isEmpty()) {
                start = "https://m.youtube.com/";
            } else if (!start.startsWith("http")) {
                start = "https://" + start;
            }
            String origin = Cookies.originOf(start);
            webView.loadUrl(origin == null ? start : origin);
        } catch (Throwable tr) {
            CrashLog.write(this, "login browser", tr);
            Toast.makeText(this, "متصفح الدخول مشتغلش على الجهاز ده.", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void openTypedUrl() {
        String typed = urlField.getText() == null ? "" : urlField.getText().toString().trim();
        if (typed.isEmpty()) return;
        if (!typed.startsWith("http")) typed = "https://" + typed;
        webView.loadUrl(typed);
    }

    private void updateStatus() {
        try {
            String cookies = CookieManager.getInstance().getCookie(currentUrl);
            int count = Cookies.parseHeader(cookies).size();
            String site = Cookies.siteOf(currentUrl);
            status.setText("الكوكيز المتاحة للموقع ده: " + count
                    + (site == null ? "" : " (" + site + ")"));
        } catch (Throwable ignored) {
        }
    }

    private void saveCookies() {
        try {
            String url = webView.getUrl() == null ? currentUrl : webView.getUrl();
            CookieManager cookieManager = CookieManager.getInstance();
            // Same site only: the page's own cookies plus the ones the site set at its root.
            String pageCookies = cookieManager.getCookie(url);
            String origin = Cookies.originOf(url);
            String rootCookies = origin == null || origin.equals(url) ? null : cookieManager.getCookie(origin);
            boolean saved = Cookies.mergeFromHeader(this, url, pageCookies, rootCookies);
            if (saved) {
                cookieManager.flush();
                Cookies.saveUserAgent(this, url, webView.getSettings().getUserAgentString());
                Diag.log(this, "cookies saved for " + Cookies.siteOf(url));
                Toast.makeText(this, getString(R.string.cookies_saved_for, Cookies.siteOf(url)),
                        Toast.LENGTH_LONG).show();
                finish();
            } else {
                Toast.makeText(this, "مفيش كوكيز محفوظة للموقع ده. اتأكد إنك عملت تسجيل دخول.", Toast.LENGTH_LONG).show();
            }
        } catch (Throwable tr) {
            CrashLog.write(this, "save cookies", tr);
            Toast.makeText(this, R.string.cookies_import_failed, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        try {
            if (webView != null) {
                webView.stopLoading();
                webView.destroy();
            }
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }
}
