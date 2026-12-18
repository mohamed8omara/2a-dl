package com.a2.a2dl;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Plays a finished download inside the app: video on the surface, audio without one.
 *
 * <p>When SponsorBlock is on and the file came from a YouTube link, the marked sponsor stretches
 * are skipped while playing. The skip is silent unless it happens: a small line names the
 * category and offers «رجّع». A video with no segments, or one whose fetch failed, plays exactly
 * as it would without the feature.
 */
public class PlayerActivity extends AppCompatActivity {

    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final List<SponsorBlock.Segment> segments = new ArrayList<>();
    private final Set<Integer> undone = new HashSet<>();
    private VideoView video;
    private View skipBar;
    private TextView skipText;
    private int shown = -1;

    public static void open(Context context, QueueItem item) {
        if (item == null || item.fileUri == null || item.fileUri.isEmpty()) return;
        Intent intent = new Intent(context, PlayerActivity.class);
        intent.setData(Uri.parse(item.fileUri));
        intent.putExtra("title", item.title);
        intent.putExtra("url", item.url);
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

        skipBar = findViewById(R.id.player_skip);
        skipText = findViewById(R.id.player_skip_text);
        findViewById(R.id.player_skip_undo).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                undoSkip();
            }
        });

        Uri uri = getIntent().getData();
        if (uri == null) {
            finish();
            return;
        }
        video = findViewById(R.id.player_video);
        MediaController controls = new MediaController(this);
        controls.setAnchorView(video);
        video.setMediaController(controls);
        video.setVideoURI(uri);
        video.setOnPreparedListener(new android.media.MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(android.media.MediaPlayer player) {
                player.setLooping(false);
                video.start();
                loadSegments();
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

    @Override
    protected void onDestroy() {
        ticker.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** Fetches the segments in the background; playback never waits for the answer. */
    private void loadSegments() {
        if (!SponsorBlock.isOn(this)) return;
        final String videoId = SponsorBlock.videoIdOf(getIntent().getStringExtra("url"));
        if (videoId == null) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<SponsorBlock.Segment> found = SponsorBlock.segments(
                        PlayerActivity.this, videoId, false);
                if (found.isEmpty()) return;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        segments.clear();
                        segments.addAll(found);
                        ticker.post(tick);
                    }
                });
            }
        }, "sponsorblock").start();
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                if (video != null && video.isPlaying()) {
                    int position = video.getCurrentPosition();
                    for (int i = 0; i < segments.size(); i++) {
                        SponsorBlock.Segment segment = segments.get(i);
                        int start = (int) (segment.start * 1000);
                        int end = (int) (segment.end * 1000);
                        if (undone.contains(i)) continue;
                        if (position >= start && position < end - 400) {
                            video.seekTo(end);
                            showSkip(i, segment);
                            break;
                        }
                    }
                }
            } catch (Throwable tr) {
                Diag.log(PlayerActivity.this, "skip tick failed: " + tr.getClass().getSimpleName());
            }
            ticker.postDelayed(this, 400);
        }
    };

    private void showSkip(int index, SponsorBlock.Segment segment) {
        shown = index;
        skipText.setText(getString(R.string.sb_skipped,
                getString(SponsorBlock.labelRes(segment.category))));
        skipBar.setVisibility(View.VISIBLE);
        ticker.removeCallbacks(hideBar);
        ticker.postDelayed(hideBar, 6000);
    }

    private final Runnable hideBar = new Runnable() {
        @Override
        public void run() {
            if (skipBar != null) skipBar.setVisibility(View.GONE);
        }
    };

    /** Puts the play head back where the skipped stretch began and leaves it alone after that. */
    private void undoSkip() {
        if (shown < 0 || shown >= segments.size()) {
            skipBar.setVisibility(View.GONE);
            return;
        }
        undone.add(shown);
        video.seekTo((int) (segments.get(shown).start * 1000));
        skipBar.setVisibility(View.GONE);
        shown = -1;
    }
}
