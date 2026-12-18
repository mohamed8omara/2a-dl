package com.a2.a2dl;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/** كل التنزيلات: the unfiltered list behind the التنزيلات screen. */
public class AllDownloadsActivity extends AppCompatActivity {

    private QueueDb db;
    private QueueAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_all_downloads);
        db = new QueueDb(this);

        RecyclerView list = findViewById(R.id.all_list);
        TextView count = findViewById(R.id.tv_all_count);
        View empty = findViewById(R.id.all_empty);

        adapter = new QueueAdapter(new QueueAdapter.Actions() {
            @Override
            public void onPause(QueueItem item) {
                send(QueueService.ACTION_PAUSE, item.id);
            }

            @Override
            public void onResume(QueueItem item) {
                send(QueueService.ACTION_RETRY, item.id);
            }

            @Override
            public void onCancel(QueueItem item) {
                send(QueueService.ACTION_CANCEL, item.id);
            }

            @Override
            public void onOpen(QueueItem item) {
                open(item);
            }

            @Override
            public void onOpenDetail(QueueItem item) {
                ItemDetailActivity.open(AllDownloadsActivity.this, item.id);
            }

            @Override
            public void onLongPress(QueueItem item) {
            }

            @Override
            public void onToggle(QueueItem item) {
            }

            @Override
            public void onPlay(QueueItem item) {
                Play.open(AllDownloadsActivity.this, item);
            }
        });

        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        List<QueueItem> items = db.all();
        adapter.submit(items);
        count.setText(getString(R.string.downloads_count, items.size()));
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void send(String action, long id) {
        Intent intent = new Intent(this, QueueService.class)
                .setAction(action)
                .putExtra(QueueService.EXTRA_ID, id);
        startService(intent);
    }

    private void open(QueueItem item) {
        if (item == null) return;
        if (item.fileUri != null && !item.fileUri.isEmpty()) {
            try {
                Intent view = new Intent(Intent.ACTION_VIEW);
                view.setDataAndType(android.net.Uri.parse(item.fileUri), "*/*");
                view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(view);
                return;
            } catch (Throwable ignored) {
                // fall through to the detail screen
            }
        }
        ItemDetailActivity.open(this, item.id);
    }
}
