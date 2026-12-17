package com.mohamed8omara.a2dl;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bottom sheet shown when a link is shared into 2A DL. */
public class ShareSheetActivity extends Activity {

    private static final Pattern URL_PATTERN =
            Pattern.compile("https?://[^\\s\"'<>]+", Pattern.CASE_INSENSITIVE);

    private String link;

    public static void open(Activity activity, String text) {
        Intent intent = new Intent(activity, ShareSheetActivity.class);
        intent.setAction(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, text);
        activity.startActivity(intent);
        activity.overridePendingTransition(R.anim.sheet_in, R.anim.sheet_out);
    }

    public static String firstUrl(String text) {
        if (text == null) return null;
        Matcher matcher = URL_PATTERN.matcher(text);
        if (!matcher.find()) return null;
        String url = matcher.group();
        while (url.endsWith(")") || url.endsWith(",") || url.endsWith(".")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.sheet_share);

        link = firstUrl(incomingText(getIntent()));
        if (link == null) {
            Toast.makeText(this, R.string.invalid_link, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        TextView tvLink = findViewById(R.id.tv_link);
        tvLink.setText(link);

        View root = findViewById(R.id.sheet_root);
        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        View body = findViewById(R.id.sheet_body);
        body.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // swallow taps on the sheet itself
            }
        });

        findViewById(R.id.btn_cancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        findViewById(R.id.btn_download).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startDownload();
            }
        });
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.sheet_in, R.anim.sheet_out);
    }

    private String incomingText(Intent intent) {
        if (intent == null) return null;
        String text = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (text != null) return text;
        CharSequence subject = intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT);
        if (subject != null) return subject.toString();
        ClipData clip = intent.getClipData();
        if (clip != null && clip.getItemCount() > 0) {
            CharSequence item = clip.getItemAt(0).getText();
            if (item != null) return item.toString();
        }
        return null;
    }

    private String selectedQuality() {
        RadioGroup group = findViewById(R.id.rg_quality);
        int id = group.getCheckedRadioButtonId();
        if (id == R.id.rb_1080) return Engine.Q_1080;
        if (id == R.id.rb_720) return Engine.Q_720;
        if (id == R.id.rb_480) return Engine.Q_480;
        if (id == R.id.rb_m4a) return Engine.Q_M4A;
        if (id == R.id.rb_mp3) return Engine.Q_MP3;
        return Engine.Q_BEST;
    }

    private String hostOf(String url) {
        try {
            String host = new URL(url).getHost();
            if (host == null) return "";
            return host.startsWith("www.") ? host.substring(4) : host;
        } catch (Exception ignored) {
            return "";
        }
    }

    private void startDownload() {
        Intent service = new Intent(this, DownloadService.class);
        service.setAction(DownloadService.ACTION_START);
        service.putExtra(DownloadService.EXTRA_URL, link);
        service.putExtra(DownloadService.EXTRA_QUALITY, selectedQuality());
        service.putExtra(DownloadService.EXTRA_LABEL, hostOf(link));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(service);
        } else {
            startService(service);
        }
        finish();
    }
}
