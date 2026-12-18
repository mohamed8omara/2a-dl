package com.a2.a2dl;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.appcompat.app.AppCompatActivity;

/** Plays a finished download inside the app: video on the surface, audio without one. */
public class PlayerActivity extends AppCompatActivity {

    public static void open(Context context, QueueItem item) {
        if (item == null || item.fileUri == null || item.fileUri.isEmpty()) return;
        Intent intent = new Intent(context, PlayerActivity.class);
        intent.setData(Uri.parse(item.fileUri));
        intent.putExtra("title", item.title);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);
        TextView title = findViewById(R.id.player_title);
        String name = getIntent().getStringExtra("title");
        title.setText(name == null || name.trim().isEmpty()
                ? getString(R.string.action_play) : name.trim());
        findViewById(R.id.player_close).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        Uri uri = getIntent().getData();
        if (uri == null) {
            finish();
            return;
        }
        VideoView video = findViewById(R.id.player_video);
        MediaController controls = new MediaController(this);
        controls.setAnchorView(video);
        video.setMediaController(controls);
        video.setVideoURI(uri);
        video.setOnPreparedListener(new android.media.MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(android.media.MediaPlayer player) {
                player.setLooping(false);
                video.start();
            }
        });
        video.setOnErrorListener(new android.media.MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(android.media.MediaPlayer player, int what, int extra) {
                android.widget.Toast.makeText(PlayerActivity.this, R.string.play_failed,
                        android.widget.Toast.LENGTH_SHORT).show();
                finish();
                return true;
            }
        });
    }
}
