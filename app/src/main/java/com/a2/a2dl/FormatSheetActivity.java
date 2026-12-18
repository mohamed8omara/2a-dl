package com.a2.a2dl;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import org.json.JSONObject;

import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The share sheet: shows the link, lets the user pick kind, quality, container and codec,
 * then pushes the job onto the queue.
 */
public class FormatSheetActivity extends AppCompatActivity {

    private static final Pattern URL_PATTERN =
            Pattern.compile("https?://[^\\s\"'<>]+", Pattern.CASE_INSENSITIVE);

    private String link = "";
    private String mediaTitle = "";
    private String kind = FormatSelector.KIND_VIDEO;

    private TextView tvTitle;
    private TextView tvMeta;
    private TextView labelContainer;
    private TextView labelCodec;
    private ChipGroup chipsKind;
    private ChipGroup chipsQuality;
    private ChipGroup chipsMaxSize;
    private long maxSizeBytes;
    private ChipGroup chipsContainer;
    private ChipGroup chipsCodec;
    private TextView tvCheck;
    private MaterialButton btnDownload;
    private org.json.JSONArray formats;
    private boolean linkOk = false;

    public static void open(android.app.Activity activity, String text) {
        Intent intent = new Intent(activity, FormatSheetActivity.class);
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
        try {
            setContentView(R.layout.sheet_format);
            start();
        } catch (Throwable tr) {
            Diag.log(this, "sheet crash: " + shortError(tr));
            Toast.makeText(this, "خطأ في فتح النافذة: " + shortError(tr), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        try {
            start();
        } catch (Throwable tr) {
            Diag.log(this, "sheet crash onNewIntent: " + shortError(tr));
        }
    }

    private void start() {
        Intent intent = getIntent();
        String incoming = incomingText(intent);
        Diag.log(this, describe(intent, incoming));

        String found = firstUrl(incoming);
        if (found == null && intent != null && intent.getData() != null) {
            found = firstUrl(intent.getData().toString());
        }
        if (found == null) {
            Diag.log(this, "no url found in share intent");
            Toast.makeText(this, R.string.invalid_link, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        link = found;

        tvTitle = findViewById(R.id.tv_title);
        tvMeta = findViewById(R.id.tv_meta);
        labelContainer = findViewById(R.id.label_container);
        labelCodec = findViewById(R.id.label_codec);
        chipsKind = findViewById(R.id.chips_kind);
        chipsQuality = findViewById(R.id.chips_quality);
        chipsMaxSize = findViewById(R.id.chips_maxsize);
        chipsContainer = findViewById(R.id.chips_container);
        chipsCodec = findViewById(R.id.chips_codec);
        tvCheck = findViewById(R.id.tv_check);
        btnDownload = findViewById(R.id.btn_download);

        tvTitle.setText(hostOf(link));
        tvMeta.setText(link);

        buildKindChips();
        buildMaxSizeChips();
        applyKind(FormatSelector.KIND_VIDEO);

        View scrim = findViewById(R.id.sheet_scrim);
        if (scrim != null) {
            scrim.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
        }

        findViewById(R.id.btn_cancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        findViewById(R.id.btn_download).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                enqueue();
            }
        });

        fetchMetadata();
    }

    private String describe(Intent intent, String text) {
        if (intent == null) return "share: null intent";
        String action = String.valueOf(intent.getAction());
        String type = String.valueOf(intent.getType());
        String data = intent.getData() == null ? "none" : intent.getData().toString();
        int length = text == null ? 0 : text.length();
        String head = text == null ? "" : text.substring(0, Math.min(60, text.length()));
        return "share: action=" + action + " type=" + type + " data=" + data
                + " textLen=" + length + " head=" + head;
    }

    private String shortError(Throwable tr) {
        String message = tr.getMessage();
        return tr.getClass().getSimpleName() + (message == null ? "" : ": " + message);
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
        Uri data = intent.getData();
        if (data != null) return data.toString();
        return null;
    }

    private String hostOf(String url) {
        try {
            String host = new URL(url).getHost();
            if (host == null) return url;
            return host.startsWith("www.") ? host.substring(4) : host;
        } catch (Exception ignored) {
            return url;
        }
    }

    private void buildKindChips() {
        chipsKind.removeAllViews();
        addChip(chipsKind, getString(R.string.kind_video), FormatSelector.KIND_VIDEO, true);
        addChip(chipsKind, getString(R.string.kind_audio), FormatSelector.KIND_AUDIO, false);
        chipsKind.setOnCheckedStateChangeListener(new ChipGroup.OnCheckedStateChangeListener() {
            @Override
            public void onCheckedChanged(ChipGroup group, java.util.List<Integer> checkedIds) {
                if (checkedIds.isEmpty()) return;
                View chip = group.findViewById(checkedIds.get(0));
                if (chip == null || chip.getTag() == null) return;
                String value = String.valueOf(chip.getTag());
                if (!value.equals(kind)) applyKind(value);
            }
        });
    }

    private void buildMaxSizeChips() {
        if (chipsMaxSize == null) return;
        chipsMaxSize.removeAllViews();
        long[] choices = new long[]{0L, 25L, 50L, 100L, 250L};
        for (long mb : choices) {
            String label = mb == 0 ? getString(R.string.maxsize_none)
                    : getString(R.string.maxsize_value, mb);
            Chip chip = (Chip) getLayoutInflater().inflate(R.layout.view_chip, chipsMaxSize, false);
            chip.setId(View.generateViewId());
            chip.setText(label);
            chip.setTag(mb);
            chip.setCheckable(true);
            chip.setChecked(mb == 0);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Object tag = v.getTag();
                    maxSizeBytes = tag == null ? 0L : (Long) tag * 1024L * 1024L;
                    updateCheck();
                }
            });
            chipsMaxSize.addView(chip);
        }
    }

    /** The quality the cap allows, or the one the user picked when nothing fits. */
    private String effectiveQuality() {
        String chosen = selected(chipsQuality, "best");
        if (maxSizeBytes <= 0) return chosen;
        boolean audio = FormatSelector.KIND_AUDIO.equals(kind);
        String best = Sizes.bestUnder(Sizes.byQuality(formats, audio), maxSizeBytes);
        return best == null ? chosen : best;
    }

    /** Writes each quality's size onto its chip once the metadata is in. */
    private void annotateQualitySizes() {
        if (formats == null || chipsQuality == null) return;
        boolean audio = FormatSelector.KIND_AUDIO.equals(kind);
        java.util.Map<String, Long> sizes = Sizes.byQuality(formats, audio);
        for (int i = 0; i < chipsQuality.getChildCount(); i++) {
            View child = chipsQuality.getChildAt(i);
            if (!(child instanceof Chip)) continue;
            Chip chip = (Chip) child;
            Object tag = chip.getTag();
            if (tag == null) continue;
            String key = String.valueOf(tag);
            if ("best".equals(key)) continue;
            Long size = sizes.get(key);
            String base = audio ? key + "k" : key + "p";
            chip.setText(size == null || size <= 0 ? base : base + " · " + human(size));
        }
    }

    private void applyKind(String value) {
        kind = value;
        boolean audio = FormatSelector.KIND_AUDIO.equals(kind);

        chipsQuality.removeAllViews();
        if (audio) {
            for (String q : FormatSelector.AUDIO_QUALITIES) {
                String label = "best".equals(q) ? getString(R.string.option_audio_best) : q + "k";
                addChip(chipsQuality, label, q, "best".equals(q));
            }
        } else {
            for (String q : FormatSelector.VIDEO_HEIGHTS) {
                String label = "best".equals(q) ? getString(R.string.quality_best) : q + "p";
                addChip(chipsQuality, label, q, "best".equals(q));
            }
        }

        chipsQuality.setOnCheckedStateChangeListener(new ChipGroup.OnCheckedStateChangeListener() {
            @Override
            public void onCheckedChanged(ChipGroup group, java.util.List<Integer> checkedIds) {
                updateCheck();
            }
        });

        chipsContainer.removeAllViews();
        if (audio) {
            labelContainer.setText(R.string.label_format);
            for (String c : FormatSelector.AUDIO_FORMATS) {
                String label = FormatSelector.AUDIO_KEEP.equals(c)
                        ? getString(R.string.option_audio_keep) : c;
                addChip(chipsContainer, label, c, FormatSelector.AUDIO_DEFAULT.equals(c));
            }
        } else {
            labelContainer.setText(R.string.label_container);
            for (String c : FormatSelector.VIDEO_CONTAINERS) {
                String label = "auto".equals(c) ? getString(R.string.option_auto) : c;
                addChip(chipsContainer, label, c, "auto".equals(c));
            }
        }

        int codecVisibility = audio ? View.GONE : View.VISIBLE;
        labelCodec.setVisibility(codecVisibility);
        chipsCodec.setVisibility(codecVisibility);
        if (!audio && chipsCodec.getChildCount() == 0) {
            for (String c : FormatSelector.VIDEO_CODECS) {
                String label;
                if ("auto".equals(c)) label = getString(R.string.option_auto);
                else if ("h264".equals(c)) label = getString(R.string.option_h264);
                else if ("vp9".equals(c)) label = getString(R.string.option_vp9);
                else label = getString(R.string.option_av1);
                addChip(chipsCodec, label, c, "auto".equals(c));
            }
        }
    }

    private void addChip(ChipGroup group, String label, String value, boolean checked) {
        Chip chip = (Chip) getLayoutInflater().inflate(R.layout.view_chip, group, false);
        chip.setId(View.generateViewId());
        chip.setText(label);
        chip.setTag(value);
        chip.setCheckable(true);
        chip.setChecked(checked);
        group.addView(chip);
    }

    private String selected(ChipGroup group, String fallback) {
        int id = group.getCheckedChipId();
        if (id == View.NO_ID) return fallback;
        View chip = group.findViewById(id);
        if (chip == null || chip.getTag() == null) return fallback;
        return String.valueOf(chip.getTag());
    }

    private void fetchMetadata() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                Engine.start(FormatSheetActivity.this);
                if (!Engine.awaitReady(120)) {
                    Diag.log(FormatSheetActivity.this, "metadata: engine not ready");
                    return;
                }
                try {
                    String json = Engine.dumpJson(FormatSheetActivity.this, link);
                    if (json == null || json.trim().isEmpty()) return;
                    String line = json.trim();
                    int newline = line.indexOf('\n');
                    if (newline > 0) line = line.substring(0, newline);
                    JSONObject object = new JSONObject(line);
                    final String title = object.optString("title", "");
                    final String uploader = object.optString("uploader", "");
                    final java.util.Set<Integer> heights = heightsOf(object);
                    if (title.isEmpty()) return;
                    mediaTitle = title;
                    final org.json.JSONArray allFormats = object.optJSONArray("formats");
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) return;
                            tvTitle.setText(title);
                            if (!uploader.isEmpty()) {
                                tvMeta.setText(uploader + " · " + hostOf(link));
                            }
                            formats = allFormats;
                            linkOk = true;
                            applyAvailability(heights);
                            annotateQualitySizes();
                            updateCheck();
                        }
                    });
                } catch (final Throwable tr) {
                    Diag.log(FormatSheetActivity.this, "metadata failed: " + shortError(tr));
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            markInvalid(shortError(tr));
                        }
                    });
                }
            }
        }, "a2dl-meta").start();
    }

    /** Every video height the site actually offers for this link, from the metadata dump. */
    private java.util.Set<Integer> heightsOf(JSONObject object) {
        java.util.Set<Integer> heights = new java.util.HashSet<>();
        try {
            org.json.JSONArray formats = object.optJSONArray("formats");
            if (formats == null) return heights;
            for (int i = 0; i < formats.length(); i++) {
                JSONObject format = formats.optJSONObject(i);
                if (format == null) continue;
                String vcodec = format.optString("vcodec", "");
                if (vcodec.isEmpty() || "none".equals(vcodec)) continue;
                int height = format.optInt("height", 0);
                if (height > 0) heights.add(height);
            }
        } catch (Throwable tr) {
            Diag.log(this, "heights parse failed: " + shortError(tr));
        }
        return heights;
    }

    /**
     * Greys out the qualities this video does not offer, so a pick can never fail for a level
     * the site never had. "best" always stays available.
     */
    private void applyAvailability(java.util.Set<Integer> heights) {
        if (heights == null || heights.isEmpty() || chipsQuality == null) return;
        int maxHeight = 0;
        for (Integer value : heights) {
            if (value != null && value > maxHeight) maxHeight = value;
        }
        for (int i = 0; i < chipsQuality.getChildCount(); i++) {
            View child = chipsQuality.getChildAt(i);
            if (!(child instanceof Chip)) continue;
            Chip chip = (Chip) child;
            String tag = chip.getTag() == null ? "" : String.valueOf(chip.getTag());
            if (tag.isEmpty() || "best".equals(tag)) continue;
            int height;
            try {
                height = Integer.parseInt(tag);
            } catch (NumberFormatException ignored) {
                continue;
            }
            boolean offered = false;
            for (Integer available : heights) {
                if (available != null && available >= height) {
                    offered = true;
                    break;
                }
            }
            chip.setEnabled(offered);
            chip.setAlpha(offered ? 1f : 0.4f);
            if (!offered && chip.isChecked()) {
                selectBestQuality();
            }
        }
        Diag.log(this, "available heights up to " + maxHeight + "p");
    }

    private void selectBestQuality() {
        for (int i = 0; i < chipsQuality.getChildCount(); i++) {
            View child = chipsQuality.getChildAt(i);
            if (!(child instanceof Chip)) continue;
            Chip chip = (Chip) child;
            if (chip.getTag() != null && "best".equals(String.valueOf(chip.getTag()))) {
                chip.setChecked(true);
                return;
            }
        }
    }

    /**
     * The direct media link for the chosen quality, taken from the metadata already fetched, so
     * the detail screen has it without another network round trip.
     */
    private String pickMediaUrl(QueueItem item) {
        if (formats == null) return "";
        boolean audio = FormatSelector.KIND_AUDIO.equals(item.kind);
        int limit = 0;
        if (!audio && item.quality != null && !"best".equals(item.quality)) {
            try {
                limit = Integer.parseInt(item.quality);
            } catch (NumberFormatException ignored) {
            }
        }
        String best = "";
        long bestSize = -1;
        for (int i = 0; i < formats.length(); i++) {
            org.json.JSONObject format = formats.optJSONObject(i);
            if (format == null) continue;
            String vcodec = format.optString("vcodec", "");
            String acodec = format.optString("acodec", "");
            boolean hasVideo = !vcodec.isEmpty() && !"none".equals(vcodec);
            boolean hasAudio = !acodec.isEmpty() && !"none".equals(acodec);
            if (audio && !hasAudio) continue;
            if (!audio && !hasVideo) continue;
            if (!audio) {
                int height = format.optInt("height", 0);
                if (limit > 0 && (height <= 0 || height > limit)) continue;
            }
            String direct = format.optString("url", "");
            if (direct.isEmpty() || !direct.startsWith("http")) continue;
            long size = format.optLong("filesize", 0);
            if (size <= 0) size = format.optLong("filesize_approx", 0);
            if (size > bestSize) {
                bestSize = size;
                best = direct;
            }
        }
        return best;
    }

    /** Shows whether the link works and what it will cost in size, before anything downloads. */
    private void updateCheck() {
        if (tvCheck == null) return;
        if (!linkOk) return;
        long bytes = estimate();
        String text = getString(R.string.check_valid);
        if (bytes > 0) {
            text = text + " · " + getString(R.string.check_size, human(bytes));
        }
        tvCheck.setText(text);
        tvCheck.setTextColor(0xFF2E7D32);
        if (btnDownload != null) btnDownload.setEnabled(true);
    }

    private void markInvalid(String reason) {
        if (tvCheck == null) return;
        String title = reason;
        try {
            ErrorTranslator.Message message = ErrorTranslator.translate(reason);
            if (message != null && message.title != null && !message.title.isEmpty()) {
                title = message.title;
            }
        } catch (Throwable ignored) {
        }
        tvCheck.setText(getString(R.string.check_invalid, title));
        tvCheck.setTextColor(0xFFC62828);
        if (btnDownload != null) btnDownload.setEnabled(false);
    }

    /** Rough size of the chosen quality, in bytes. 0 when the site does not say. */
    private long estimate() {
        if (formats == null) return 0;
        boolean audio = FormatSelector.KIND_AUDIO.equals(kind);
        String height = effectiveQuality();
        int limit = 0;
        if (!audio && !"best".equals(height)) {
            try {
                limit = Integer.parseInt(height);
            } catch (NumberFormatException ignored) {
            }
        }
        long bestVideo = 0;
        boolean bestVideoHasAudio = false;
        long bestAudio = 0;
        for (int i = 0; i < formats.length(); i++) {
            org.json.JSONObject format = formats.optJSONObject(i);
            if (format == null) continue;
            long size = format.optLong("filesize", 0);
            if (size <= 0) size = format.optLong("filesize_approx", 0);
            if (size <= 0) continue;
            String vcodec = format.optString("vcodec", "");
            String acodec = format.optString("acodec", "");
            boolean hasVideo = !vcodec.isEmpty() && !"none".equals(vcodec);
            boolean hasAudio = !acodec.isEmpty() && !"none".equals(acodec);
            if (hasAudio && !hasVideo && size > bestAudio) bestAudio = size;
            if (audio || !hasVideo) continue;
            int h = format.optInt("height", 0);
            if (limit > 0 && (h <= 0 || h > limit)) continue;
            if (size > bestVideo) {
                bestVideo = size;
                bestVideoHasAudio = hasAudio;
            }
        }
        if (audio) return bestAudio;
        if (bestVideo <= 0) return 0;
        return bestVideoHasAudio ? bestVideo : bestVideo + bestAudio;
    }

    private String human(long bytes) {
        double mb = bytes / (1024.0 * 1024.0);
        if (mb >= 1024) return String.format(java.util.Locale.US, "%.1f GB", mb / 1024.0);
        if (mb >= 1) return String.format(java.util.Locale.US, "%.0f MB", mb);
        return String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0);
    }

    private boolean playlistConfirmed;

    private void enqueue() {
        if (!playlistConfirmed && Playlists.isPlaylist(link)) {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(R.string.playlist_title)
                    .setMessage(R.string.playlist_message)
                    .setPositiveButton(R.string.playlist_all, new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface dialog, int which) {
                            playlistConfirmed = true;
                            enqueuePlaylistAll();
                        }
                    })
                    .setNeutralButton(R.string.playlist_pick, new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface dialog, int which) {
                            playlistConfirmed = true;
                            startActivity(PlaylistPickerActivity.intent(FormatSheetActivity.this,
                                    link, kind, selected(chipsQuality, "best"),
                                    selected(chipsContainer,
                                            FormatSelector.KIND_AUDIO.equals(kind)
                                                    ? FormatSelector.AUDIO_DEFAULT : "auto"),
                                    FormatSelector.KIND_AUDIO.equals(kind)
                                            ? "auto" : selected(chipsCodec, "auto")));
                            finish();
                        }
                    })
                    .setNegativeButton(R.string.playlist_single, new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface dialog, int which) {
                            playlistConfirmed = true;
                            enqueue();
                        }
                    })
                    .show();
            return;
        }
        QueueItem item = new QueueItem();
        item.url = link;
        item.kind = kind;
        item.quality = effectiveQuality();
        item.container = selected(chipsContainer,
                FormatSelector.KIND_AUDIO.equals(kind) ? FormatSelector.AUDIO_DEFAULT : "auto");
        item.codec = FormatSelector.KIND_AUDIO.equals(kind) ? "auto" : selected(chipsCodec, "auto");
        item.label = FormatSelector.label(kind, item.container, item.quality, item.codec);
        // The queue fills in the real title when the sheet could not read it in time.
        item.title = mediaTitle;
        item.mediaUrl = pickMediaUrl(item);
        item.status = QueueItem.STATUS_QUEUED;
        item.createdAt = System.currentTimeMillis();

        QueueService.enqueue(this, item);
        Diag.log(this, "queued " + Diag.link(item.url) + " as " + item.label);
        Toast.makeText(this, R.string.in_queue, Toast.LENGTH_SHORT).show();
        finish();
    }

    /** The whole playlist, every video with the format chosen in this sheet. */
    private void enqueuePlaylistAll() {
        Toast.makeText(this, R.string.playlist_reading, Toast.LENGTH_SHORT).show();
        final String quality = selected(chipsQuality, "best");
        final String container = selected(chipsContainer,
                FormatSelector.KIND_AUDIO.equals(kind) ? FormatSelector.AUDIO_DEFAULT : "auto");
        final String codec = FormatSelector.KIND_AUDIO.equals(kind)
                ? "auto" : selected(chipsCodec, "auto");
        new Thread(new Runnable() {
            @Override
            public void run() {
                java.util.List<QueueItem> entries = null;
                String failure = null;
                try {
                    Engine.awaitReady(240);
                    entries = Engine.playlistEntries(FormatSheetActivity.this, link);
                } catch (Throwable tr) {
                    failure = tr.getClass().getSimpleName();
                    Diag.log(FormatSheetActivity.this, "playlist read failed: " + failure);
                }
                final java.util.List<QueueItem> found = entries;
                final String error = failure;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (found == null || found.isEmpty()) {
                            Toast.makeText(FormatSheetActivity.this,
                                    error == null ? R.string.playlist_empty : R.string.playlist_failed,
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        for (QueueItem item : found) {
                            item.kind = kind;
                            item.quality = quality;
                            item.container = container;
                            item.codec = codec;
                            item.label = FormatSelector.label(kind, container, quality, codec);
                            QueueService.enqueue(FormatSheetActivity.this, item);
                        }
                        Diag.log(FormatSheetActivity.this, "playlist queued: " + found.size());
                        Toast.makeText(FormatSheetActivity.this,
                                getString(R.string.playlist_added, found.size()),
                                Toast.LENGTH_SHORT).show();
                        finish();
                    }
                });
            }
        }, "a2dl-playlist").start();
    }
}
