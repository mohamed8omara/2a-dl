package com.a2.a2dl;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/**
 * «اختار فيديوهات»: the entries of a playlist, each with a tick, and one button that queues
 * what is ticked. Reached from the download sheet when the link is a playlist; it is not part
 * of the browser toolbar and it does not touch the download pill.
 */
public class PlaylistPickerActivity extends AppCompatActivity {

    private static final String EXTRA_URL = "url";
    private static final String EXTRA_KIND = "kind";
    private static final String EXTRA_QUALITY = "quality";
    private static final String EXTRA_CONTAINER = "container";
    private static final String EXTRA_CODEC = "codec";

    private final List<QueueItem> entries = new ArrayList<>();
    private final List<Boolean> picked = new ArrayList<>();
    private PickerAdapter adapter;
    private TextView title;
    private TextView all;
    private TextView empty;
    private MaterialButton download;
    private String url;
    private String kind;
    private String quality;
    private String container;
    private String codec;

    public static Intent intent(Context context, String url, String kind, String quality,
                                String container, String codec) {
        Intent intent = new Intent(context, PlaylistPickerActivity.class);
        intent.putExtra(EXTRA_URL, url);
        intent.putExtra(EXTRA_KIND, kind);
        intent.putExtra(EXTRA_QUALITY, quality);
        intent.putExtra(EXTRA_CONTAINER, container);
        intent.putExtra(EXTRA_CODEC, codec);
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_playlist_picker);

        url = getIntent().getStringExtra(EXTRA_URL);
        kind = getIntent().getStringExtra(EXTRA_KIND);
        quality = getIntent().getStringExtra(EXTRA_QUALITY);
        container = getIntent().getStringExtra(EXTRA_CONTAINER);
        codec = getIntent().getStringExtra(EXTRA_CODEC);
        if (kind == null) kind = FormatSelector.KIND_VIDEO;
        if (quality == null) quality = "best";
        if (container == null) {
            container = FormatSelector.KIND_AUDIO.equals(kind)
                    ? FormatSelector.AUDIO_DEFAULT : "auto";
        }
        if (codec == null) codec = "auto";

        title = findViewById(R.id.picker_title);
        all = findViewById(R.id.picker_all);
        empty = findViewById(R.id.picker_empty);
        download = findViewById(R.id.picker_download);

        RecyclerView list = findViewById(R.id.picker_list);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new PickerAdapter();
        list.setAdapter(adapter);

        findViewById(R.id.picker_all).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                pickAll();
            }
        });
        download.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                enqueuePicked();
            }
        });

        load();
    }

    /** Reads the playlist in the background; the list is only shown once it is in. */
    private void load() {
        if (url == null || url.isEmpty()) {
            empty.setText(R.string.playlist_failed);
            empty.setVisibility(View.VISIBLE);
            return;
        }
        empty.setVisibility(View.VISIBLE);
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<QueueItem> found = null;
                boolean failed = false;
                try {
                    Engine.awaitReady(240);
                    found = Engine.playlistEntries(PlaylistPickerActivity.this, url);
                } catch (Throwable tr) {
                    failed = true;
                    Diag.log(PlaylistPickerActivity.this,
                            "playlist picker read failed: " + tr.getClass().getSimpleName());
                }
                final List<QueueItem> result = found;
                final boolean error = failed;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (result == null || result.isEmpty()) {
                            empty.setText(error ? R.string.playlist_failed : R.string.playlist_empty);
                            empty.setVisibility(View.VISIBLE);
                            return;
                        }
                        entries.clear();
                        entries.addAll(result);
                        picked.clear();
                        for (int i = 0; i < entries.size(); i++) picked.add(Boolean.TRUE);
                        empty.setVisibility(View.GONE);
                        adapter.notifyDataSetChanged();
                        updateCount();
                        updateButton();
                    }
                });
            }
        }, "a2dl-playlist-picker").start();
    }

    private void pickAll() {
        if (entries.isEmpty()) return;
        boolean allPicked = true;
        for (Boolean value : picked) {
            if (!value) {
                allPicked = false;
                break;
            }
        }
        for (int i = 0; i < picked.size(); i++) picked.set(i, !allPicked);
        adapter.notifyDataSetChanged();
        updateButton();
    }

    private void updateCount() {
        title.setText(getString(R.string.playlist_count, entries.size()));
    }

    private void updateButton() {
        int count = 0;
        for (Boolean value : picked) if (value) count++;
        download.setEnabled(count > 0);
        download.setText(count == 0
                ? getString(R.string.playlist_download)
                : getString(R.string.playlist_download_count, count));
        all.setText(count == picked.size() && count > 0
                ? R.string.playlist_select_none : R.string.playlist_select_all);
    }

    /** Queues every ticked entry with the format chosen in the sheet. */
    private void enqueuePicked() {
        int added = 0;
        for (int i = 0; i < entries.size() && i < picked.size(); i++) {
            if (!picked.get(i)) continue;
            QueueItem item = entries.get(i);
            item.kind = kind;
            item.quality = quality;
            item.container = container;
            item.codec = codec;
            item.label = FormatSelector.label(kind, container, quality, codec);
            item.status = QueueItem.STATUS_QUEUED;
            item.createdAt = System.currentTimeMillis();
            QueueService.enqueue(this, item);
            added++;
        }
        if (added == 0) return;
        Diag.log(this, "playlist picker queued: " + added);
        Toast.makeText(this, getString(R.string.playlist_added, added), Toast.LENGTH_SHORT).show();
        finish();
    }

    private class PickerAdapter extends RecyclerView.Adapter<PickerAdapter.Row> {

        class Row extends RecyclerView.ViewHolder {
            final CheckBox check;
            final TextView titleView;
            final TextView indexView;

            Row(View view) {
                super(view);
                check = view.findViewById(R.id.entry_check);
                titleView = view.findViewById(R.id.entry_title);
                indexView = view.findViewById(R.id.entry_index);
            }
        }

        @NonNull
        @Override
        public Row onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_playlist_entry, parent, false);
            return new Row(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Row holder, int position) {
            final int index = position;
            QueueItem item = entries.get(position);
            holder.titleView.setText(item.title == null || item.title.trim().isEmpty()
                    ? item.url : item.title);
            holder.indexView.setText(String.valueOf(position + 1));
            holder.check.setChecked(picked.get(position));
            holder.itemView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    picked.set(index, !picked.get(index));
                    notifyItemChanged(index);
                    updateButton();
                }
            });
        }

        @Override
        public int getItemCount() {
            return entries.size();
        }
    }
}
